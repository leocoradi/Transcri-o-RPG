package rolou.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import rolou.Rolagem
import rolou.recursos.Res
import rolou.recursos.arrow_back
import rolou.tema.Espaco

/** Onde aparecem as frases curtas de "deu certo": acima do rodapé, sem cobrir botão nem o tempo da gravação. */
val LocalAvisos = staticCompositionLocalOf<SnackbarHostState?> { null }

/** O desenho comum das telas: título, ações, conteúdo que rola e um rodapé fixo ao alcance do polegar. */
@Composable
fun Moldura(
    titulo: String,
    volta: (() -> Unit)? = null,
    acoes: @Composable RowScope.() -> Unit = {},
    abas: @Composable () -> Unit = {},
    rodape: (@Composable () -> Unit)? = null,
    lista: LazyListState = rememberLazyListState(),
    conteudo: LazyListScope.() -> Unit,
) = Column(Modifier.fillMaxSize()) {
    // Com letra grande, o título não cabe ao lado dos botões.
    val embaixo = letraGrande && volta != null
    val nome = @Composable { m: Modifier -> Text(titulo, m.semantics { heading() }, maxLines = 2, overflow = TextOverflow.Ellipsis, style = if (volta == null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge) }
    Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = if (volta == null) Espaco.e4 else Espaco.e1, top = Espaco.e2, end = Espaco.e2, bottom = Espaco.e2),
            Arrangement.spacedBy(Espaco.e1), Alignment.CenterVertically,
        ) {
            if (volta != null) BotaoIcone(Res.drawable.arrow_back, "Voltar", volta)
            if (embaixo) Spacer(Modifier.weight(1f)) else nome(Modifier.weight(1f))
            acoes()
        }
        if (embaixo) nome(Modifier.padding(horizontal = Espaco.e4, vertical = Espaco.e1))
        abas()
    }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(if (rodape == null) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)) else Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)))) {
        // Linha de texto longa demais cansa: na tela larga o conteúdo fica no meio, com até 640 dp.
        val lado = ((maxWidth - 640.dp) / 2).coerceAtLeast(Espaco.e4)
        LazyColumn(Modifier.fillMaxSize(), lista, PaddingValues(lado, Espaco.e1, lado, Espaco.e6), verticalArrangement = Arrangement.spacedBy(Espaco.e4), content = conteudo)
        Rolagem(lista)
        LocalAvisos.current?.let { SnackbarHost(it, Modifier.align(Alignment.BottomCenter)) }
    }
    rodape?.invoke()
}

/** Faixa branca presa embaixo. */
@Composable
fun Rodape(conteudo: @Composable () -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider()
        Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(Espaco.e4, Espaco.e3), Alignment.Center) {
            conteudo()
        }
    }
}

@Composable
fun Carregando(texto: String, modifier: Modifier = Modifier) =
    Column(modifier.fillMaxWidth().padding(Espaco.e6).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Espaco.e3), Alignment.CenterHorizontally) {
        CircularProgressIndicator()
        Detalhe(texto)
    }
