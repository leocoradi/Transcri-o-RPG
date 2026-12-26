package rolou

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rolou.audio.Aviso
import rolou.audio.Gravador
import rolou.audio.GravaBlocos
import rolou.audio.Parada
import rolou.audio.Tocador
import rolou.dados.Acervo
import rolou.dados.Ajustes
import rolou.dados.Campanha
import rolou.dados.Etapa
import rolou.dados.GuardaAjustes
import rolou.dados.Motor
import rolou.dados.Sessao
import rolou.dados.Transcricao
import rolou.fala.Arquivo
import rolou.fala.Modelo
import rolou.fala.Modelos
import rolou.fala.PorApi
import rolou.fala.Processador
import rolou.fala.SemEspaco
import rolou.fala.Transcritor
import rolou.llm.Chave
import rolou.llm.Chaves
import rolou.llm.CofreFechado
import rolou.llm.Envios
import rolou.llm.Funcao
import rolou.llm.LOCAL
import rolou.llm.Provedor
import rolou.llm.Uso
import rolou.llm.motivo
import rolou.rede.RespostaRuim

class Gravacao(val sessao: String, val gravador: Gravador)

/** [feito] e [total] em segundos de áudio, ou em bytes durante o download. */
data class Andamento(val sessao: String?, val etapa: Etapa, val feito: Double, val total: Double, val restamSegundos: Double? = null) {
    val fracao get() = if (total > 0) (feito / total).coerceIn(0.0, 1.0).toFloat() else 0f
}

data class Importando(val nome: String, val fracao: Float)

/**
 * O app sem as telas: uma gravação por vez e uma fila de transcrição. Vive enquanto o processo viver.
 * Abrir lê o disco, então quem cria usa uma thread de trabalho.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Rolou(val aparelho: Aparelho, endereco: (Provedor) -> String = Provedor::endereco) {
    init {
        // Na primeira vez no computador a pasta não existe, e o Java responde zero de espaço livre para pasta que não existe.
        check(aparelho.pasta.isDirectory || aparelho.pasta.mkdirs()) { "Não consegui criar a pasta do app" }
    }

    val acervo = Acervo(File(aparelho.pasta, "dados"))
    val ajustes = GuardaAjustes(File(aparelho.pasta, "ajustes.json"))
    val tocador = Tocador(aparelho::saida)
    private val modelos = Modelos(File(aparelho.pasta, "modelos"))
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val chaves = Chaves(File(aparelho.pasta, "chaves.json"), aparelho::chaveMestra, endereco)
    /** Quem faz as funções de LLM sem chave: no computador, um modelo que roda nele. */
    val semChave = if (aparelho.temOllama) listOf(LOCAL) else emptyList()
    val envios = Envios(acervo, chaves, escopo, ::uso, ::glossario)

    private val _gravacao = MutableStateFlow<Gravacao?>(null)
    val gravacao: StateFlow<Gravacao?> = _gravacao.asStateFlow()
    internal val _andamento = MutableStateFlow<Andamento?>(null)
    val andamento: StateFlow<Andamento?> = _andamento.asStateFlow()
    internal val _importando = MutableStateFlow<Importando?>(null)
    val importando: StateFlow<Importando?> = _importando.asStateFlow()
    private val _recados = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Frases curtas que a tela mostra uma vez. */
    val recados: SharedFlow<String> = _recados.asSharedFlow()

    // Um por vez, na ordem dos toques: uma correção não cobre a seguinte, e quem lê já vê a última.
    private val textos = Dispatchers.IO.limitedParallelism(1)
    private val fila = Channel<Unit>(Channel.CONFLATED)
    @Volatile private var naVez: String? = null
    @Volatile private var parar = false

    init {
        escopo.launch { for (x in fila) esvaziaFila() }
        escopo.launch {
            // O relógio da notificação anda sozinho: só a troca entre gravando e pausado interessa aqui.
            val gravando = _gravacao.flatMapLatest { g ->
                g?.gravador?.estado?.distinctUntilChangedBy { it.pausado }?.map { Trabalho.Gravando(it.pausado, it.segundos) } ?: flowOf(null)
            }
            combine(gravando, _andamento, _importando, envios.atual) { g, a, i, e ->
                when {
                    g != null -> g
                    a != null -> Trabalho.Processando(titulo(a.etapa), (a.fracao * 100).toInt() / 100f)
                    i != null -> Trabalho.Processando("Importando ${i.nome}", i.fracao)
                    e != null -> Trabalho.Processando(if (e.funcao == Funcao.Resumo) "Resumindo a sessão" else "Revisando a transcrição", e.fracao)
                    else -> null
                }
            }.distinctUntilChanged().collect(aparelho::trabalho)
        }
    }

    fun recado(texto: String) { _recados.tryEmit(texto) }

    // Gravação

    fun grava(campanha: String, nome: String) {
        if (_gravacao.value != null) return
        tocador.pausa()
        val s = Sessao(campanha = campanha, nome = nome, inicio = System.currentTimeMillis())
        if (!guarda { acervo.salva(s) }) return
        val g = Gravador(acervo.pastaSom(s.id), aparelho::microfone, aparelho.bateria)
        _gravacao.value = Gravacao(s.id, g)
        g.comeca()
        escopo.launch { acompanha(s.id, g) }
    }

    private suspend fun acompanha(id: String, g: Gravador) {
        var antes = emptySet<Aviso>()
        val fim = g.estado.first { e ->
            for (a in e.avisos - antes) aparelho.alerta(titulo(a), texto(a))
            antes = e.avisos
            e.parada != null
        }
        if (fim.segundos == 0.0) {
            tira(id)
            recado(if (fim.parada == Parada.SemMicrofone) "O microfone não abriu. Veja se outro app está usando e se o Rolou tem permissão." else "Nada foi gravado.")
        } else {
            acervo.anda(id) { it.copy(segundos = fim.segundos, etapa = Etapa.Parada, aviso = if (fim.parada == Parada.DiscoCheio) "A gravação parou porque o espaço acabou. O que foi gravado está salvo." else null) }
            if (fim.parada == Parada.DiscoCheio) aparelho.alerta("A gravação parou", "O espaço do aparelho acabou. O que foi gravado está salvo.")
        }
        _gravacao.value = null
        // Sem espaço a transcrição não teria onde salvar, e começar apagaria da tela o aviso de por que parou.
        if (fim.segundos > 0 && fim.parada != Parada.DiscoCheio && prontoParaTranscrever()) transcreve(id)
    }

    fun encerraGravacao() { _gravacao.value?.let { g -> escopo.launch { g.gravador.encerra() } } }

    fun marcaGravacao() {
        val g = _gravacao.value ?: return
        marca(g.sessao, g.gravador.estado.value.segundos)
    }

    fun marca(sessao: String, segundos: Double) {
        if (muda(sessao) { it.copy(marcas = (it.marcas + segundos).distinct().sorted()) }) recado("Momento marcado em ${hms(segundos)}.")
    }

    /** Toca um trecho da sessão aberta. Durante uma gravação não: o som da sessão velha entraria na nova. */
    fun ouve(de: Double, ate: Double? = null) {
        if (_gravacao.value != null) recado("Encerre a gravação atual para ouvir.") else if (ate == null) tocador.toca(de) else tocador.toca(de, ate)
    }

    // Importação

    fun importa(audio: AudioExterno, campanha: String) {
        if (_importando.value != null) return recado("Espere a importação atual terminar.")
        _importando.value = Importando(audio.nome, 0f)
        escopo.launch {
            val s = Sessao(campanha = campanha, nome = audio.nome, inicio = System.currentTimeMillis(), etapa = Etapa.Parada)
            try {
                acervo.importa(s) { pasta ->
                    // De 1 em 1%: o som chega em pedaços de 23 ms, e a tela não precisa se redesenhar a cada um.
                    GravaBlocos(pasta).use { b -> audio.decodifica { som, f -> b.escreve(som); _importando.value = Importando(audio.nome, (f * 100).toInt() / 100f) } }
                }
                recado("Áudio importado.")
                if (prontoParaTranscrever()) transcreve(s.id)
            } catch (e: Exception) {
                recado("Não deu para importar ${audio.nome}. Veja se o arquivo é um áudio e se há espaço livre.")
            } finally {
                _importando.value = null
            }
        }
    }

    // Transcrição

    private fun arquivos(a: Ajustes): List<Arquivo> = Modelo.Vozes.arquivos + when (a.motor) {
        Motor.Preciso -> Modelo.Preciso.arquivos
        Motor.Rapido -> Modelo.Rapido.arquivos
        Motor.Api -> emptyList()
    }

    /** Bytes que faltam baixar para o motor escolhido. */
    fun faltaBaixar(a: Ajustes = ajustes.atuais.value) = modelos.faltam(arquivos(a))

    // Download grande só começa quando a pessoa pede: pode ser internet do celular. Envio por API também, que tem custo.
    private fun prontoParaTranscrever() = ajustes.atuais.value.motor != Motor.Api && faltaBaixar() == 0L

    fun transcreve(id: String) {
        acervo.anda(id) { it.copy(etapa = Etapa.Fila, aviso = null) }
        fila.trySend(Unit)
    }

    fun paraTranscricao(id: String) {
        if (naVez == id) parar = true else acervo.anda(id) { it.copy(etapa = Etapa.Parada) }
    }

    /** O sistema mandou parar (limite de tempo do Android). O que foi feito fica salvo. */
    fun paraTudo(motivo: String) {
        parar = true
        envios.para()
        acervo.sessoes.value.filter { it.processando }.forEach { s -> acervo.anda(s.id) { it.copy(etapa = Etapa.Parada, aviso = motivo) } }
    }

    /** Baixa o modelo escolhido sem ter uma sessão na fila, para usar sem internet depois. */
    fun baixaModelo() {
        if (_andamento.value != null) return
        escopo.launch {
            parar = false
            try {
                baixa(null) { !parar }
            } catch (e: Exception) {
                recado(explica(e, true))
            } finally {
                _andamento.value = null
            }
        }
    }

    fun paraDownload() { parar = true }

    private suspend fun esvaziaFila() {
        while (true) {
            // Gravar tem prioridade: o processador e a bateria são da gravação até ela acabar.
            _gravacao.first { it == null }
            val s = acervo.sessoes.value.filter { it.etapa == Etapa.Fila }.minByOrNull { it.inicio } ?: return
            processa(s.id)
        }
    }

    private fun processa(id: String) {
        parar = false
        naVez = id
        val segue = { !parar && _gravacao.value == null }
        val a = ajustes.atuais.value
        val api = if (a.motor == Motor.Api) uso(Funcao.Audio) else null
        // Parou por causa de uma gravação: volta para a fila e continua depois dela.
        val interrompe = { acervo.anda(id) { if (it.processando) it.copy(etapa = if (parar) Etapa.Parada else Etapa.Fila) else it } }
        try {
            if (a.motor == Motor.Api && api == null) return acervo.anda(id) { it.copy(etapa = Etapa.Parada, aviso = "Falta escolher, em Ajustes, o provedor que vai transcrever.") }
            if (faltaBaixar(a) > 0) {
                acervo.anda(id) { it.copy(etapa = Etapa.Baixando) }
                baixa(id, segue)
            }
            val som = acervo.som(id)
            val p = Processador(acervo.pasta(id), som)
            if (segue() && !p.textoPronto) {
                acervo.anda(id) { it.copy(etapa = Etapa.Transcrevendo) }
                val andou = relogio(id, Etapa.Transcrevendo, som.segundos)
                modelos.silero().use { voz ->
                    val nomes = { glossario(id) }
                    val r = when {
                        api != null -> PorApi(chaves.conta(api.first), api.second.modelo, segue, nomes = nomes)
                        a.motor == Motor.Rapido -> modelos.parakeet(aparelho.fios)
                        else -> modelos.whisper(aparelho.fios, nomes)
                    }
                    try {
                        p.transcreve(Transcritor(som, r, voz), segue) { ate -> andou(ate); acervo.anda(id) { s -> s.copy(transcrito = ate) } }
                    } finally {
                        (r as? AutoCloseable)?.close()
                    }
                }
            }
            if (segue()) {
                acervo.anda(id) { it.copy(etapa = Etapa.Vozes) }
                modelos.vozes(aparelho.fios).use { p.separaVozes(it, segue, relogio(id, Etapa.Vozes, som.segundos)) }
            }
            if (segue()) {
                val t = p.monta(glossario(id))
                // Resposta de LLM sobre uma transcrição anterior apontaria para as falas erradas.
                for (f in Funcao.entries) envios.descarta(id, f)
                acervo.salva(id, t)
                // Se a ficha não couber, isto falha antes de limpar os passos já feitos, e dá para continuar daqui.
                acervo.muda(id) { it.copy(etapa = Etapa.Pronta, pessoas = t.pessoas.size, aviso = null) }
                p.limpa()
            } else interrompe()
        } catch (e: Exception) {
            // Parar no meio de um envio também cai aqui.
            if (!segue()) return interrompe()
            acervo.anda(id) {
                val pelaApi = api != null && it.etapa == Etapa.Transcrevendo
                it.copy(etapa = Etapa.Parada, aviso = if (pelaApi) "${motivo(e, api.first.provedor, api.second.modelo)} $SALVO" else explica(e, it.etapa == Etapa.Baixando))
            }
        } catch (e: OutOfMemoryError) {
            acervo.anda(id) { it.copy(etapa = Etapa.Parada, aviso = SEM_MEMORIA) }
        } finally {
            naVez = null
            _andamento.value = null
        }
    }

    private fun baixa(id: String?, segue: () -> Boolean) {
        val quais = arquivos(ajustes.atuais.value)
        val andou = relogio(id, Etapa.Baixando, quais.sumOf { it.bytes }.toDouble())
        modelos.baixa(quais, segue) { falta -> andou(quais.sumOf { it.bytes } - falta.toDouble()) }
    }

    /** O que está em disco, com as correções que ainda estavam a caminho. */
    suspend fun transcricao(id: String): Result<Transcricao> = withContext(textos) { runCatching { acervo.transcricao(id) ?: error("sem transcrição") } }

    /** Guarda uma correção: nome, autoria, junção de pessoas ou texto revisado. Dá false se o disco recusar. */
    fun corrige(id: String, t: Transcricao): Deferred<Boolean> = escopo.async(textos) {
        guarda { acervo.salva(id, t); acervo.muda(id) { it.copy(pessoas = t.pessoas.size) } }
    }

    /** Escreve algo pequeno que a tela pediu. Se o disco recusar, avisa e devolve false. */
    private fun guarda(faz: () -> Unit): Boolean = try { faz(); true } catch (e: IOException) { recado("Não deu para salvar. Veja se há espaço livre."); false }

    fun salva(c: Campanha) = guarda { acervo.salva(c) }
    fun apagaCampanha(id: String) = guarda { acervo.apagaCampanha(id) }
    fun muda(id: String, como: (Sessao) -> Sessao) = guarda { acervo.muda(id, como) }
    fun ajusta(como: (Ajustes) -> Ajustes) = guarda { ajustes.muda(como) }

    // Provedores

    /** A chave, o modelo e o preço escolhidos para uma função; null se falta escolher ou se a chave foi apagada. */
    fun uso(f: Funcao, a: Ajustes = ajustes.atuais.value): Pair<Chave, Uso>? = a.usos[f]?.let { u -> (semChave + chaves.lista.value).find { it.id == u.chave }?.let { it to u } }

    /** Pergunta ao provedor se ele aceita a chave e guarda cifrada. Devolve o que há de errado, ou null se guardou. */
    suspend fun cadastra(p: Provedor, apelido: String, segredo: String): String? = withContext(Dispatchers.IO) {
        if (segredo.length < 16 || segredo.any { it !in '!'..'~' }) return@withContext "A chave parece incompleta. Copie de novo no site do provedor."
        val aceitou = try {
            chaves.conta(p, segredo).confere()
            true
        } catch (e: IOException) {
            // O Google responde 400 para chave errada, e os outros, 401 ou 403.
            if (e is RespostaRuim && e.codigo in listOf(400, 401, 403)) return@withContext "O provedor recusou esta chave. Veja se ela é d${p.comArtigo} e se foi copiada inteira."
            false
        }
        // Quem cancelou durante o teste não quer a chave guardada.
        ensureActive()
        try {
            val c = chaves.cadastra(p, apelido, segredo)
            // Função que ainda não tem provedor passa a usar este, com o modelo sugerido.
            ajustes.muda { a -> a.copy(usos = a.usos + Funcao.entries.filter { uso(it, a) == null }.mapNotNull { f -> p.sugere(f)?.let { f to Uso(c.id, it.modelo, it.entrada, it.saida) } }) }
            recado(if (aceitou) "Chave salva. O provedor aceitou." else "Chave salva. Não deu para testar agora.")
            null
        } catch (e: CofreFechado) {
            "O cofre de chaves deste aparelho não abriu, e o app não guarda chave sem cifrar."
        } catch (e: IOException) {
            "Não deu para salvar. Veja se há espaço livre."
        }
    }

    fun apagaChave(id: String) { if (guarda { chaves.apaga(id) }) recado("Chave apagada.") }

    fun glossario(id: String): List<String> {
        val campanha = acervo.sessoes.value.find { it.id == id }?.campanha
        return acervo.campanhas.value.find { it.id == campanha }?.glossario.orEmpty()
    }

    /** Conta o tempo que falta pela velocidade desta rodada, que muda de aparelho para aparelho. */
    private fun relogio(id: String?, etapa: Etapa, total: Double): (Double) -> Unit {
        var primeiro: Pair<Double, Long>? = null
        _andamento.value = Andamento(id, etapa, 0.0, total)
        return { feito ->
            val agora = System.nanoTime()
            val (de, quando) = primeiro ?: (feito to agora).also { primeiro = it }
            val passou = (agora - quando) / 1e9
            val restam = if (feito > de && passou > 5) (total - feito) * passou / (feito - de) else null
            _andamento.value = Andamento(id, etapa, feito, total, restam)
        }
    }

    // Exclusão

    fun apaga(id: String) {
        if (_gravacao.value?.sessao == id) return
        if (naVez == id) parar = true
        if (envios.atual.value?.sessao == id) envios.para()
        if (tocador.estado.value.sessao == id) tocador.fecha()
        escopo.launch { tira(id) }
    }

    private fun tira(id: String) {
        // No Windows, um arquivo aberto por um instante impede a troca de nome da pasta.
        for (i in 1..20) try { return acervo.apaga(id) } catch (e: IOException) { Thread.sleep(100) }
        recado(if (acervo.sessoes.value.any { it.id == id }) "Não deu para apagar a sessão agora. Tente de novo." else "Parte dos arquivos está em uso. O Rolou termina de apagar quando abrir de novo.")
    }
}

private const val SEM_MEMORIA = "Faltou memória para o modelo de fala. Feche outros apps ou use o modo Rápido em Ajustes."

private const val SALVO = "O que já foi feito está salvo."

private fun explica(e: Exception, baixando: Boolean) = when (e) {
    is SemEspaco -> "Faltam ${tamanho(e.faltam)} de espaço para baixar o modelo de fala."
    is IOException -> if (baixando) "A conexão caiu. $SALVO" else "Não deu para ler ou gravar os arquivos da sessão. Veja se há espaço livre."
    else -> if (e.message.orEmpty().contains("alloc", true)) SEM_MEMORIA else "Algo falhou neste trecho. $SALVO"
}

fun titulo(e: Etapa) = when (e) {
    Etapa.Baixando -> "Baixando o modelo de fala"
    Etapa.Vozes -> "Separando as vozes"
    Etapa.Fila -> "Na fila"
    else -> "Transcrevendo"
}

fun titulo(a: Aviso) = when (a) {
    Aviso.BateriaBaixa -> "Bateria baixa"
    Aviso.BateriaNoFim -> "Bateria no fim"
    Aviso.PoucoEspaco -> "Pouco espaço"
    Aviso.MicrofoneTomado -> "Microfone bloqueado ou em uso"
    Aviso.MicrofoneMudo -> "O microfone só entrega silêncio"
    Aviso.MicrofoneCaiu -> "O microfone parou de responder"
}

fun texto(a: Aviso) = when (a) {
    Aviso.BateriaBaixa -> "Ligue o carregador para não perder o fim da sessão."
    Aviso.BateriaNoFim -> "O aparelho pode desligar a qualquer momento. O que foi gravado até aqui está salvo."
    Aviso.PoucoEspaco -> "Cabe menos de meia hora de gravação. Libere espaço para continuar depois disso."
    Aviso.MicrofoneTomado -> "Este trecho fica em silêncio. Depois de uma ligação ou de outro app, o som volta sozinho. Se você bloqueou o microfone nos atalhos do Android, libere por lá."
    Aviso.MicrofoneMudo -> "Veja se ele está desligado no teclado, no próprio microfone ou nos ajustes do sistema. O aviso some quando o som chegar."
    Aviso.MicrofoneCaiu -> "O app está tentando de novo. O que já foi gravado está salvo."
}
