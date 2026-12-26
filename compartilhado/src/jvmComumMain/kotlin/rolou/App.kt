package rolou

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.DrawableResource
import rolou.recursos.Res
import rolou.recursos.error
import rolou.recursos.graphic_eq
import rolou.recursos.menu_book
import rolou.recursos.settings
import rolou.tema.TemaRolou
import rolou.ui.Botao
import rolou.ui.Carregando
import rolou.ui.Icone
import rolou.ui.LocalAvisos
import rolou.ui.LocalLarga
import rolou.ui.Navegacao
import rolou.ui.Tela
import rolou.ui.TelaAjustes
import rolou.ui.TelaCampanha
import rolou.ui.TelaCampanhas
import rolou.ui.TelaGravando
import rolou.ui.TelaNova
import rolou.ui.TelaRevisao
import rolou.ui.TelaSessao
import rolou.ui.TelaSessoes
import rolou.ui.Vazio

@Composable
fun App(partida: Partida, escuro: Boolean = isSystemInDarkTheme()) = TemaRolou(escuro) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val estado by partida.estado.collectAsState()
        val aberto = estado
        if (aberto == null) Box(Modifier.fillMaxSize(), Alignment.Center) { Carregando("Abrindo suas sessões") }
        else aberto.fold({ Telas(it) }, {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                Vazio(Res.drawable.error, "Não deu para ler as sessões", "Os arquivos continuam no aparelho. Tente abrir de novo.", erro = true) { Botao("Tentar de novo", partida::tenta) }
            }
        })
    }
}

private enum class Menu(val tela: Tela, val nome: String, val icone: DrawableResource, val convite: String) {
    Sessoes(Tela.Sessoes, "Sessões", Res.drawable.graphic_eq, "Escolha uma sessão para ler, ouvir e corrigir."),
    Campanhas(Tela.Campanhas, "Campanhas", Res.drawable.menu_book, "Escolha uma campanha para editar o glossário."),
    Ajustes(Tela.Ajustes, "Ajustes", Res.drawable.settings, ""),
}

/** Uma palavra só: com letra grande ela encolhe até caber, porque partida ao meio não se lê. */
@Composable
private fun NomeDoMenu(nome: String) = Text(nome, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(8.sp, LocalTextStyle.current.fontSize))

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Telas(rolou: Rolou, nav: Navegacao = rememberSaveable(saver = Navegacao.Guarda) { Navegacao() }) {
    val guarda = rememberSaveableStateHolder()
    val avisos = remember { SnackbarHostState() }
    LaunchedEffect(rolou) { rolou.recados.collectLatest { avisos.showSnackbar(it) } }
    BackHandler(nav.pilha.size > 1 || nav.raiz != Tela.Sessoes) { if (nav.pilha.size > 1) nav.volta() else nav.menu(Tela.Sessoes) }
    // Tela que saiu da pilha esquece o que tinha: a gravação seguinte pergunta de novo se todo mundo concordou.
    val abertas = remember { mutableSetOf<Tela>() }
    LaunchedEffect(nav.pilha) {
        (abertas - nav.pilha.toSet()).forEach { guarda.removeState(it.toString()) }
        abertas.clear()
        abertas += nav.pilha
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val larga = maxWidth >= 840.dp
        CompositionLocalProvider(LocalLarga provides larga, LocalAvisos provides avisos) {
            if (larga) Row {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    for (m in Menu.entries) NavigationRailItem(nav.raiz == m.tela, { nav.menu(m.tela) }, { Icone(m.icone) }, label = { NomeDoMenu(m.nome) })
                }
                if (nav.raiz == Tela.Ajustes) Mostra(rolou, nav, nav.topo, guarda, Modifier.weight(1f))
                else {
                    // Os avisos curtos aparecem em um lugar só: na tela aberta por último.
                    CompositionLocalProvider(LocalAvisos provides avisos.takeIf { nav.pilha.size == 1 }) { Mostra(rolou, nav, nav.raiz, guarda, Modifier.width(360.dp)) }
                    VerticalDivider(Modifier.fillMaxHeight())
                    if (nav.pilha.size > 1) Mostra(rolou, nav, nav.topo, guarda, Modifier.weight(1f))
                    else Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) { Text(Menu.entries.first { it.tela == nav.raiz }.convite, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            } else Column {
                val raiz = nav.pilha.size == 1
                Mostra(rolou, nav, nav.topo, guarda, Modifier.weight(1f).then(if (raiz) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) else Modifier))
                if (raiz) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    for (m in Menu.entries) NavigationBarItem(nav.raiz == m.tela, { nav.menu(m.tela) }, { Icone(m.icone) }, label = { NomeDoMenu(m.nome) })
                }
            }
        }
    }
}

@Composable
private fun Mostra(rolou: Rolou, nav: Navegacao, tela: Tela, guarda: SaveableStateHolder, modifier: Modifier) = Box(modifier) {
    guarda.SaveableStateProvider(tela.toString()) {
        when (tela) {
            Tela.Sessoes -> TelaSessoes(rolou, nav)
            Tela.Campanhas -> TelaCampanhas(rolou, nav)
            Tela.Ajustes -> TelaAjustes(rolou)
            Tela.Nova -> TelaNova(rolou, nav)
            Tela.Gravando -> TelaGravando(rolou, nav)
            is Tela.Sessao -> TelaSessao(rolou, nav, tela.id)
            is Tela.Revisao -> TelaRevisao(rolou, nav, tela.id)
            is Tela.Campanha -> TelaCampanha(rolou, nav, tela.id)
        }
    }
}
