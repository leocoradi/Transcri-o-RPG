package rolou.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import rolou.Andamento
import rolou.Rolou
import rolou.audio.BYTES_POR_SEGUNDO
import rolou.dados.Etapa
import rolou.dados.Motor
import rolou.dados.Sessao
import rolou.dados.Transcricao
import rolou.dolar
import rolou.duracao
import rolou.hms
import rolou.llm.Funcao
import rolou.porcento
import rolou.recursos.Res
import rolou.recursos.article
import rolou.recursos.check
import rolou.recursos.cloud
import rolou.recursos.cloud_off
import rolou.recursos.delete
import rolou.recursos.download
import rolou.recursos.edit
import rolou.recursos.error
import rolou.recursos.group
import rolou.recursos.menu_book
import rolou.recursos.more_vert
import rolou.recursos.search
import rolou.tamanho
import rolou.tema.Espaco
import rolou.titulo

private enum class Janela { Exportar, Mais, Renomear, Campanha, Apagar }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaSessao(rolou: Rolou, nav: Navegacao, id: String) {
    val sessoes by rolou.acervo.sessoes.collectAsState()
    val s = sessoes.find { it.id == id }
    // Apagada por aqui ou por outra tela: não há o que mostrar.
    if (s == null) { LaunchedEffect(id) { nav.volta() }; return }
    val andamento by rolou.andamento.collectAsState()
    var janela by rememberSaveable { mutableStateOf<Janela?>(null) }
    var aba by rememberSaveable { mutableIntStateOf(0) }
    var busca by rememberSaveable { mutableStateOf<String?>(null) }
    var soMarcados by rememberSaveable { mutableStateOf(false) }
    // null enquanto lê o disco; falha quando o arquivo não abre.
    var lida by remember(id) { mutableStateOf<Result<Transcricao>?>(null) }
    LaunchedEffect(id, s.etapa) {
        if (s.etapa == Etapa.Pronta) lida = rolou.transcricao(id)
    }
    val t = lida?.getOrNull()?.takeIf { s.etapa == Etapa.Pronta }
    val corrige: (Transcricao) -> Unit = { nova -> lida = Result.success(nova); rolou.corrige(id, nova) }
    val listas = List(3) { rememberLazyListState() }
    LaunchedEffect(busca) { if (!busca.isNullOrBlank()) listas[0].scrollToItem(0) }
    val teclado = WindowInsets.ime
    val densidade = LocalDensity.current
    // Com o teclado aberto, o player tomaria o lugar dos achados.
    val digitando by remember(teclado, densidade) { derivedStateOf { busca != null && aba == 0 && teclado.getBottom(densidade) > 0 } }

    Moldura(
        s.nome, nav::volta,
        acoes = {
            if (t != null && aba == 0) BotaoIcone(Res.drawable.search, "Buscar na transcrição", { busca = if (busca == null) "" else null })
            if (t != null) BotaoIcone(Res.drawable.download, "Copiar ou exportar", { janela = Janela.Exportar })
            BotaoIcone(Res.drawable.more_vert, "Mais opções", { janela = Janela.Mais })
        },
        abas = {
            val abas = @Composable { listOf("Transcrição", "Pessoas", "Resumo").forEachIndexed { i, nome -> Tab(aba == i, { aba = i }, Modifier.heightIn(min = 48.dp), text = { Text(nome, maxLines = 1, style = MaterialTheme.typography.titleSmall) }) } }
            val fundo = MaterialTheme.colorScheme.background
            if (t != null) if (letraGrande) PrimaryScrollableTabRow(aba, containerColor = fundo, edgePadding = 0.dp, tabs = abas) else PrimaryTabRow(aba, containerColor = fundo, tabs = abas)
            if (t != null && aba == 0) busca?.let { CampoDeBusca(it) { b -> busca = b } }
        },
        rodape = if (digitando) null else ({ Reprodutor(rolou, s) }),
        lista = listas[aba],
    ) {
        when {
            s.processando -> processando(rolou, s, andamento.takeIf { it?.sessao == id })
            s.etapa != Etapa.Pronta -> item { Parada(rolou, s) }
            lida == null -> item { Carregando("Abrindo a transcrição") }
            t == null -> item {
                Vazio(Res.drawable.error, "Não deu para abrir a transcrição", "O áudio continua salvo. Dá para transcrever de novo.", erro = true) { Botao("Transcrever de novo", { rolou.transcreve(id) }) }
            }
            aba == 0 -> abaTranscricao(rolou, s, t, busca.orEmpty().trim(), soMarcados, { soMarcados = it }, corrige)
            aba == 1 -> abaPessoas(rolou, s, t, corrige)
            else -> abaResumo(rolou, s, t)
        }
    }
    when (janela) {
        Janela.Exportar -> t?.let { FolhaExportar(rolou, s, it) { janela = null } }
        Janela.Mais -> Folha("Sessão", { janela = null }) {
            Opcao(Res.drawable.edit, "Renomear") { janela = Janela.Renomear }
            Opcao(Res.drawable.menu_book, "Trocar campanha") { janela = Janela.Campanha }
            if (t?.falas?.any { it.texto != null } == true) Opcao(Res.drawable.article, "Revisar com LLM") { janela = null; nav.abre(Tela.Revisao(id)) }
            Opcao(Res.drawable.delete, "Apagar sessão") { janela = Janela.Apagar }
        }
        Janela.Renomear -> FolhaNome("Renomear", s.nome, { janela = null }) { nome -> rolou.muda(id) { it.copy(nome = nome) } }
        Janela.Campanha -> FolhaCampanha(rolou, s) { janela = null }
        Janela.Apagar -> Folha("Apagar esta sessão?", { janela = null }) {
            Text("Apaga áudio, amostras de voz e textos deste aparelho. Não dá para desfazer.")
            Escolhas {
                Botao("Manter", { janela = null }, tipo = Tipo.Texto)
                Botao("Apagar sessão", { janela = null; rolou.apaga(id) }, tipo = Tipo.Perigo)
            }
        }
        null -> {}
    }
}

@Composable
private fun Opcao(icone: DrawableResource, nome: String, aoTocar: () -> Unit) = Linha(aoTocar) { Icone(icone); Text(nome) }

/** Áudio salvo e transcrição por fazer: porque nunca começou, porque a pessoa parou ou porque algo falhou. */
@Composable
private fun Parada(rolou: Rolou, s: Sessao) {
    val ajustes by rolou.ajustes.atuais.collectAsState()
    val internet by rolou.aparelho.internet.collectAsState()
    val falta = remember(s, ajustes) { rolou.faltaBaixar() }
    val comecou = s.transcrito > 0
    val porApi = ajustes.motor == Motor.Api
    val resta = s.segundos - s.transcrito
    Vazio(
        if (s.aviso != null) Res.drawable.error else Res.drawable.article,
        if (comecou) "A transcrição parou em ${hms(s.transcrito)}" else "Ainda sem transcrição",
        listOfNotNull(
            s.aviso ?: if (comecou) "O que foi feito está salvo. Continue do mesmo ponto." else "O áudio está salvo: ${duracao(s.segundos)}. Transcreva quando quiser.",
            if (falta > 0) "Antes, o app baixa o modelo ${if (porApi) "que separa as vozes" else "de fala"}: ${tamanho(falta)}, uma vez só." + if (porApi) "" else " Depois disso, transcreve sem internet." else null,
        ).joinToString("\n\n"),
        erro = s.aviso != null,
    ) {
        if (porApi) PorApi(rolou, s, resta)
        else Botao(if (falta > 0) "Baixar e transcrever" else if (comecou) "Continuar" else "Transcrever agora", { rolou.transcreve(s.id) })
        if (!internet && (porApi || falta > 0)) Recado(Res.drawable.cloud_off, "Sem internet", if (porApi) "O envio espera a conexão voltar." else "O download espera a conexão voltar.")
    }
}

/** O áudio só sai depois que a pessoa vê para onde vai, quanto pesa e quanto deve custar. */
@Composable
private fun PorApi(rolou: Rolou, s: Sessao, resta: Double) {
    val chaves by rolou.chaves.lista.collectAsState()
    val ajustes by rolou.ajustes.atuais.collectAsState()
    val internet by rolou.aparelho.internet.collectAsState()
    val uso = remember(ajustes, chaves) { rolou.uso(Funcao.Audio) }
    // Terminada a transcrição, falta só separar as vozes, que é feito aqui.
    if (resta < 1) return Botao("Continuar", { rolou.transcreve(s.id) })
    Cartao {
        Etiqueta("Sai do aparelho", Res.drawable.cloud)
        if (uso != null) Text("O áudio vai para ${uso.first.provedor.comArtigo}, com a chave ${uso.first.apelido}. São ${duracao(resta)}, ${tamanho((resta * BYTES_POR_SEGUNDO).toLong())}. Custo estimado: ${dolar(resta / 3600 * uso.second.entrada)}.")
        LinhaProvedor(rolou, Funcao.Audio)
        Botao(if (s.transcrito > 0) "Continuar" else "Enviar e transcrever", { rolou.transcreve(s.id) }, ligado = uso != null && internet)
    }
}

private fun LazyListScope.processando(rolou: Rolou, s: Sessao, a: Andamento?) {
    item {
        val gravacao by rolou.gravacao.collectAsState()
        Cartao {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Forte(titulo(a?.etapa ?: Etapa.Fila)); if (a != null) Medida(porcento(a.fracao.toDouble())) }
            Barra(a?.fracao ?: 0f, titulo(a?.etapa ?: Etapa.Fila))
            Detalhe(
                when {
                    gravacao != null -> "Espera a gravação atual terminar. O que foi feito está salvo."
                    a == null -> "Começa quando a sessão anterior terminar."
                    a.restamSegundos == null -> "Calculando quanto falta. ${rolou.aparelho.dicaDeTela}"
                    else -> "Faltam cerca de ${duracao(maxOf(60.0, a.restamSegundos))} nesta etapa. ${rolou.aparelho.dicaDeTela}"
                },
            )
        }
    }
    item {
        Column {
            Passo(Res.drawable.check, "Áudio salvo", duracao(s.segundos))
            if (a?.etapa == Etapa.Baixando) Passo(Res.drawable.download, "Modelo de fala", "${tamanho(a.feito.toLong())} de ${tamanho(a.total.toLong())}")
            val texto = s.etapa == Etapa.Vozes
            Passo(if (texto) Res.drawable.check else Res.drawable.article, "Transcrição", if (texto) "Pronta" else if (s.transcrito > 0) "${hms(s.transcrito)} de ${hms(s.segundos)}" else "Ainda não começou")
            Passo(Res.drawable.group, "Separação das vozes", if (texto) "Em andamento" else "Começa depois da transcrição")
            Passo(Res.drawable.article, "Resumo básico", "Sai no fim, sem LLM")
        }
    }
    item {
        // Para no fim do trecho que está no meio, o que leva alguns segundos.
        var parando by remember(s.etapa) { mutableStateOf(false) }
        Botao(if (parando) "Parando" else "Parar por enquanto", { parando = true; rolou.paraTranscricao(s.id) }, Modifier.fillMaxWidth(), Tipo.Contorno, ligado = !parando)
    }
}

@Composable
private fun Passo(icone: DrawableResource, nome: String, detalhe: String) =
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = Espaco.e2), Arrangement.spacedBy(Espaco.e3), Alignment.CenterVertically) { Icone(icone); Rotulo(nome, detalhe) }

@Composable
fun FolhaNome(titulo: String, atual: String, fecha: () -> Unit, salva: (String) -> Unit) = Folha(titulo, fecha) {
    var nome by rememberSaveable { mutableStateOf(atual) }
    Campo("Nome", nome, { nome = it })
    Escolhas {
        Botao("Cancelar", fecha, tipo = Tipo.Texto)
        Botao("Salvar nome", { salva(nome.trim()); fecha() }, ligado = nome.isNotBlank())
    }
}

@Composable
private fun FolhaCampanha(rolou: Rolou, s: Sessao, fecha: () -> Unit) = Folha("Campanha da sessão", fecha) {
    val campanhas by rolou.acervo.campanhas.collectAsState()
    var escolhida by rememberSaveable { mutableStateOf(s.campanha.takeIf { c -> campanhas.any { it.id == c } }.orEmpty()) }
    for (c in campanhas) Escolher(c.nome, escolhida == c.id, { escolhida = c.id })
    Escolher("Sem campanha", escolhida == "", { escolhida = "" })
    Botao("Salvar", { rolou.muda(s.id) { it.copy(campanha = escolhida) }; fecha() })
}
