package rolou.dados

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import rolou.audio.Som

internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** Escreve ao lado e troca de uma vez: um corte de energia deixa o arquivo antigo ou o novo, nunca metade. */
internal fun File.gravaInteiro(texto: String) {
    parentFile?.mkdirs()
    val novo = File("$path.novo")
    FileOutputStream(novo).use { it.write(texto.toByteArray()); it.fd.sync() }
    Files.move(novo.toPath(), toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
}

/** Campanhas e sessões em arquivos na pasta do app. Cada sessão é uma pasta, então apagar a pasta apaga tudo dela. */
class Acervo(raiz: File) {
    private val arquivoCampanhas = File(raiz, "campanhas.json")
    private val pastaSessoes = File(raiz, "sessoes")
    private val _campanhas: MutableStateFlow<List<Campanha>>
    private val _sessoes: MutableStateFlow<List<Sessao>>
    val campanhas: StateFlow<List<Campanha>> get() = _campanhas.asStateFlow()
    val sessoes: StateFlow<List<Sessao>> get() = _sessoes.asStateFlow()

    init {
        pastaSessoes.listFiles { f -> f.name.endsWith(APAGANDO) || f.name.endsWith(IMPORTANDO) }.orEmpty().forEach { it.deleteRecursively() }
        _campanhas = MutableStateFlow(
            try {
                if (arquivoCampanhas.exists()) json.decodeFromString(arquivoCampanhas.readText()) else emptyList()
            } catch (_: IllegalArgumentException) {
                // Fica guardado ao lado, e o app abre: as sessões não dependem das campanhas.
                Files.move(arquivoCampanhas.toPath(), File("${arquivoCampanhas.path}.estragado").toPath(), REPLACE_EXISTING)
                emptyList()
            },
        )
        _sessoes = MutableStateFlow(
            pastaSessoes.listFiles { f -> f.isDirectory }.orEmpty().mapNotNull { p ->
                // Ficha perdida ou estragada não pode esconder o áudio: a sessão aparece com outro nome.
                runCatching { json.decodeFromString<Sessao>(File(p, "sessao.json").readText()) }.getOrElse {
                    val segundos = som(p.name).segundos
                    if (segundos == 0.0) null else Sessao(p.name, "", "Sessão recuperada", p.lastModified(), segundos, Etapa.Parada)
                }
            }.map(::recupera).sortedByDescending { it.inicio },
        )
    }

    fun pasta(sessao: String) = File(pastaSessoes, sessao)
    fun pastaSom(sessao: String) = File(pasta(sessao), "som")
    fun som(sessao: String) = Som(pastaSom(sessao))

    /**
     * O app fechou no meio de alguma coisa: o que chegou ao disco continua valendo. A transcrição não recomeça sozinha,
     * porque se foi ela que derrubou o app (falta de memória), ele cairia de novo a cada abertura.
     */
    private fun recupera(s: Sessao): Sessao = when {
        s.etapa == Etapa.Gravando -> s.copy(etapa = Etapa.Parada, segundos = som(s.id).segundos, aviso = "A gravação parou antes do fim, porque o app foi fechado. O que foi gravado até ali está salvo.").also(::tentaEscrever)
        s.processando -> s.copy(etapa = Etapa.Parada, aviso = "O app foi fechado durante a transcrição. O que foi feito está salvo. Se fechar de novo, o modo rápido, em Ajustes, pede menos memória.").also(::tentaEscrever)
        else -> s
    }

    /** Escreve o som de um arquivo de fora numa pasta provisória; só vira sessão quando termina. */
    fun importa(s: Sessao, enche: (File) -> Unit) {
        val p = File(pastaSessoes, s.id + IMPORTANDO)
        try {
            enche(File(p, "som"))
            val segundos = Som(File(p, "som")).segundos
            if (segundos == 0.0) throw IOException("O arquivo não tem áudio")
            val pronta = s.copy(segundos = segundos)
            escreve(pronta, p)
            Files.move(p.toPath(), pasta(s.id).toPath(), ATOMIC_MOVE)
            mostra(pronta)
        } finally {
            p.deleteRecursively()
        }
    }

    @Synchronized
    fun apagaCampanha(id: String) {
        val novas = _campanhas.value.filter { it.id != id }
        arquivoCampanhas.gravaInteiro(json.encodeToString(novas))
        _campanhas.value = novas
        _sessoes.value.filter { it.campanha == id }.forEach { salva(it.copy(campanha = "")) }
    }

    @Synchronized
    fun salva(c: Campanha) {
        val novas = (_campanhas.value.filter { it.id != c.id } + c).sortedBy { it.nome.lowercase() }
        arquivoCampanhas.gravaInteiro(json.encodeToString(novas))
        _campanhas.value = novas
    }

    @Synchronized
    fun salva(s: Sessao) {
        escreve(s)
        mostra(s)
    }

    /** Muda a versão atual, e não a que a tela tinha em mãos: a transcrição pode estar andando ao mesmo tempo. */
    @Synchronized
    fun muda(sessao: String, como: (Sessao) -> Sessao) {
        _sessoes.value.find { it.id == sessao }?.let { salva(como(it)) }
    }

    /** Para o que o próprio app conta (etapa, duração): vale mesmo com o disco cheio, e a ficha se acerta na próxima escrita ou ao abrir. */
    @Synchronized
    fun anda(sessao: String, como: (Sessao) -> Sessao) {
        _sessoes.value.find { it.id == sessao }?.let(como)?.let { mostra(it); tentaEscrever(it) }
    }

    @Synchronized
    private fun mostra(s: Sessao) { _sessoes.value = (_sessoes.value.filter { it.id != s.id } + s).sortedByDescending { it.inicio } }

    private fun escreve(s: Sessao, em: File = pasta(s.id)) = File(em, "sessao.json").gravaInteiro(json.encodeToString(s))
    private fun tentaEscrever(s: Sessao) { try { escreve(s) } catch (_: IOException) { } }

    fun transcricao(sessao: String): Transcricao? =
        File(pasta(sessao), "transcricao.json").takeIf { it.exists() }?.let { json.decodeFromString(it.readText()) }

    /** Sessão apagada enquanto a transcrição terminava não volta ao disco. */
    @Synchronized
    fun salva(sessao: String, t: Transcricao) {
        if (_sessoes.value.any { it.id == sessao }) File(pasta(sessao), "transcricao.json").gravaInteiro(json.encodeToString(t))
    }

    /** Áudio, amostras, transcrição e resumos. A pasta some da lista antes de começar a apagar. */
    @Synchronized
    fun apaga(sessao: String) {
        val p = pasta(sessao)
        val indo = File(pastaSessoes, sessao + APAGANDO)
        if (p.exists()) Files.move(p.toPath(), indo.toPath(), ATOMIC_MOVE)
        _sessoes.value = _sessoes.value.filter { it.id != sessao }
        if (!indo.deleteRecursively()) throw IOException("Parte dos arquivos não pôde ser apagada; o app tenta de novo quando abrir")
    }

    private companion object {
        const val APAGANDO = ".apagando"
        const val IMPORTANDO = ".importando"
    }
}
