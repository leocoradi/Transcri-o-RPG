package rolou.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rolou.Rolou
import rolou.audio.Aviso
import rolou.audio.altura
import rolou.audio.horasQueCabem
import rolou.comMicrofone
import rolou.data
import rolou.duracao
import rolou.hms
import rolou.hmsFalado
import rolou.quantos
import rolou.recursos.Res
import rolou.recursos.battery_alert
import rolou.recursos.battery_full
import rolou.recursos.bookmark_add
import rolou.recursos.error
import rolou.recursos.group
import rolou.recursos.mic
import rolou.recursos.pause
import rolou.recursos.sd_card
import rolou.recursos.sd_card_alert
import rolou.recursos.stop
import rolou.tema.Espaco
import rolou.texto
import rolou.titulo

private class Folga(val horas: Double, val carga: Int?)

@Composable
fun TelaNova(rolou: Rolou, nav: Navegacao) {
    val campanhas by rolou.acervo.campanhas.collectAsState()
    var concordou by rememberSaveable { mutableStateOf(false) }
    var negado by remember { mutableStateOf(false) }
    var campanha by rememberSaveable { mutableStateOf(rolou.acervo.sessoes.value.firstOrNull()?.campanha.orEmpty()) }
    val padrao = remember { "Sessão de ${data(System.currentTimeMillis())}" }
    var nome by rememberSaveable { mutableStateOf(padrao) }
    val folga by produceState<Folga?>(null) { value = withContext(Dispatchers.IO) { Folga(horasQueCabem(rolou.aparelho.pasta.usableSpace), rolou.aparelho.bateria.carga()) } }
    val cheio = folga?.let { it.horas < 0.02 } == true
    val comeca = comMicrofone({ negado = true }) {
        rolou.grava(campanha, nome.trim().ifEmpty { padrao })
        nav.mostra(Tela.Gravando)
    }

    Moldura("Nova gravação", nav::volta, rodape = {
        Rodape { Botao("Começar a gravar", comeca, Modifier.fillMaxWidth(), Tipo.Gravar, Res.drawable.mic, ligado = concordou && !cheio) }
    }) {
        if (negado) item {
            Recado(Res.drawable.error, "O microfone está bloqueado", "O Rolou precisa dele para gravar. Libere nos ajustes do sistema, na parte de permissões do app, e tente de novo.", erro = true)
        }
        item {
            Cartao {
                Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e3)) {
                    Icone(Res.drawable.group)
                    Rotulo("Avise a mesa", "A sessão será gravada e o áudio fica neste aparelho. Grave só se todo mundo concordar.")
                }
                Marcar("Todo mundo concordou", concordou, { concordou = it })
            }
        }
        item {
            val opcoes = campanhas.map { it.id } + ""
            Seletor("Campanha", opcoes, campanha.takeIf { it in opcoes } ?: "", { id -> campanhas.find { it.id == id }?.nome ?: "Sem campanha" }, { campanha = it }, "Os nomes da campanha ajudam a transcrição.")
        }
        item { Campo("Nome da sessão", nome, { nome = it }) }
        folga?.let { f ->
            item {
                if (f.horas < 1) Recado(Res.drawable.sd_card_alert, if (cheio) "Sem espaço para gravar" else "Cabem ${duracao(f.horas * 3600)} de áudio", "Libere espaço no aparelho antes de começar.", erro = cheio)
                else Fato(Res.drawable.sd_card, "Cabem cerca de ${quantos(f.horas.toInt(), "hora", "horas")} de áudio")
                Fato(if ((f.carga ?: 100) <= 30) Res.drawable.battery_alert else Res.drawable.battery_full, f.carga?.let { "Bateria em $it%" } ?: "Ligado na tomada")
            }
        }
    }
}

@Composable
private fun Fato(icone: org.jetbrains.compose.resources.DrawableResource, texto: String) =
    Row(Modifier.heightIn(min = 40.dp), Arrangement.spacedBy(Espaco.e3), Alignment.CenterVertically) { Icone(icone); Text(texto) }

@Composable
fun TelaGravando(rolou: Rolou, nav: Navegacao) {
    val gravacao by rolou.gravacao.collectAsState()
    val ultima = remember { mutableStateOf(gravacao) }
    val g = gravacao
    LaunchedEffect(g) {
        if (g != null) { ultima.value = g; return@LaunchedEffect }
        // Acabou: pelo botão, por falta de espaço ou porque o microfone nem abriu. Neste último caso não há sessão para mostrar.
        val id = ultima.value?.sessao
        if (id != null && rolou.acervo.sessoes.value.any { it.id == id }) nav.mostra(Tela.Sessao(id)) else nav.menu(Tela.Sessoes)
    }
    if (g == null) return Carregando("Guardando a gravação")

    val estado by g.gravador.estado.collectAsState()
    val sessoes by rolou.acervo.sessoes.collectAsState()
    val campanhas by rolou.acervo.campanhas.collectAsState()
    val s = sessoes.find { it.id == g.sessao }
    var encerrar by rememberSaveable { mutableStateOf(false) }
    val niveis = remember { mutableStateListOf<Float>().apply { repeat(40) { add(0f) } } }
    LaunchedEffect(g) { g.gravador.estado.collect { niveis.removeAt(0); niveis += altura(it.nivel) } }
    val salvoEm = remember(estado.blocos) { estado.segundos }

    Moldura(if (estado.pausado) "Gravação pausada" else "Gravando", nav::volta, rodape = {
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(Espaco.e4, Espaco.e2, Espaco.e4, Espaco.e4), Arrangement.spacedBy(Espaco.e4)) {
            Botao(
                "Marcar momento" + s?.marcas?.size?.let { if (it > 0) " ($it)" else "" }.orEmpty(), rolou::marcaGravacao,
                Modifier.fillMaxWidth().heightIn(min = 64.dp), Tipo.Contorno, Res.drawable.bookmark_add,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f))
                BotaoDado(if (estado.pausado) Res.drawable.mic else Res.drawable.pause, if (estado.pausado) "Continuar gravação" else "Pausar gravação", { g.gravador.pausa(!estado.pausado) }, parado = estado.pausado)
                Box(Modifier.weight(1f), Alignment.Center) { Botao("Encerrar", { encerrar = true }, tipo = Tipo.Texto, icone = Res.drawable.stop) }
            }
        }
    }) {
        item {
            Column(Modifier.fillMaxWidth().padding(top = Espaco.e3), Arrangement.spacedBy(Espaco.e4), Alignment.CenterHorizontally) {
                Detalhe(campanhas.find { it.id == s?.campanha }?.nome ?: s?.nome.orEmpty())
                Text(
                    hms(estado.segundos), Modifier.semantics { contentDescription = "Tempo gravado: ${hmsFalado(estado.segundos)}" },
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 48.sp, lineHeight = 56.sp),
                )
                Onda(niveis, if (estado.pausado) 0 else niveis.size)
                Detalhe(
                    when {
                        estado.pausado -> "Nada está sendo gravado agora."
                        estado.blocos == 0 -> "O áudio é salvo a cada minuto."
                        else -> "Último bloco salvo há ${quantos((estado.segundos - salvoEm).toInt(), "segundo", "segundos")}"
                    },
                )
            }
        }
        for (a in Aviso.entries) if (a in estado.avisos) item(a) {
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) {
                Recado(
                    when (a) { Aviso.BateriaBaixa, Aviso.BateriaNoFim -> Res.drawable.battery_alert; Aviso.PoucoEspaco -> Res.drawable.sd_card_alert; else -> Res.drawable.mic },
                    titulo(a), texto(a), erro = a == Aviso.BateriaNoFim || a == Aviso.MicrofoneMudo || a == Aviso.MicrofoneCaiu,
                )
            }
        }
        if (!estado.pausado) item { Detalhe("${rolou.aparelho.dicaDeTela} A gravação continua.", Modifier.fillMaxWidth(), TextAlign.Center) }
    }
    if (encerrar) Folha("Encerrar a gravação?", { encerrar = false }) {
        Text("O áudio gravado até aqui, ${duracao(estado.segundos)}, fica salvo neste aparelho.")
        Escolhas {
            Botao("Continuar gravando", { encerrar = false }, tipo = Tipo.Texto)
            Botao("Encerrar", { encerrar = false; rolou.encerraGravacao() })
        }
    }
}
