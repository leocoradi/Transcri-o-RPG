package rolou.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import rolou.tema.Espaco
import rolou.tema.LocalCoresRolou

/** Tela com espaço para lista e detalhe lado a lado. */
val LocalLarga = staticCompositionLocalOf { false }

/** Letra do sistema bem maior que o normal: o que ficava em uma linha passa a ocupar duas. */
val letraGrande @Composable get() = LocalDensity.current.fontScale > 1.3f

enum class Tipo { Cheio, Gravar, Contorno, Texto, Perigo }

@Composable
fun Botao(texto: String, aoTocar: () -> Unit, modifier: Modifier = Modifier, tipo: Tipo = Tipo.Cheio, icone: DrawableResource? = null, ligado: Boolean = true) {
    val c = MaterialTheme.colorScheme
    val cores = when (tipo) {
        Tipo.Cheio -> ButtonDefaults.buttonColors()
        Tipo.Gravar -> ButtonDefaults.buttonColors(c.tertiaryContainer, c.onTertiaryContainer)
        Tipo.Perigo -> ButtonDefaults.buttonColors(c.error, c.onError)
        else -> ButtonDefaults.textButtonColors()
    }
    Button(
        aoTocar, modifier.heightIn(min = 48.dp), ligado, MaterialTheme.shapes.small, cores, null,
        if (tipo == Tipo.Contorno) BorderStroke(1.dp, c.outline) else null,
        PaddingValues(horizontal = if (tipo == Tipo.Texto) 12.dp else 20.dp, vertical = 12.dp),
    ) {
        if (icone != null) Icone(icone, Modifier.padding(end = Espaco.e2))
        Text(texto, textAlign = TextAlign.Center)
    }
}

/** Ícone que só enfeita um texto ao lado; o leitor de tela pula. */
@Composable
fun Icone(qual: DrawableResource, modifier: Modifier = Modifier, cor: Color = androidx.compose.material3.LocalContentColor.current) =
    Icon(painterResource(qual), null, modifier, cor)

/** Botão só com ícone. [nome] é lido pelo leitor de tela e aparece ao passar o mouse ou segurar o dedo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BotaoIcone(icone: DrawableResource, nome: String, aoTocar: () -> Unit, modifier: Modifier = Modifier, destaque: Boolean = false, ligado: Boolean = true) {
    val c = MaterialTheme.colorScheme
    TooltipBox(TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above), { PlainTooltip { Text(nome) } }, rememberTooltipState()) {
        IconButton(
            aoTocar, modifier.size(48.dp), ligado,
            if (destaque) IconButtonDefaults.iconButtonColors(c.tertiaryContainer, c.onTertiaryContainer) else IconButtonDefaults.iconButtonColors(contentColor = c.onSurface),
            shape = MaterialTheme.shapes.small,
        ) { Icon(painterResource(icone), nome) }
    }
}

@Composable
fun Cartao(modifier: Modifier = Modifier, aoTocar: (() -> Unit)? = null, aberto: Boolean = false, conteudo: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    val borda = if (aberto) BorderStroke(2.dp, c.primary) else BorderStroke(1.dp, c.outlineVariant)
    val dentro: @Composable () -> Unit = { Column(Modifier.fillMaxWidth().padding(Espaco.e4), Arrangement.spacedBy(Espaco.e3), content = conteudo) }
    if (aoTocar == null) Surface(modifier, MaterialTheme.shapes.small, c.surfaceContainer, border = borda, content = dentro)
    else Surface(aoTocar, modifier.semantics { if (aberto) selected = true }, shape = MaterialTheme.shapes.small, color = c.surfaceContainer, border = borda, content = dentro)
}

@Composable
fun Titulo(texto: String, modifier: Modifier = Modifier) = Text(texto, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)

/** Nome de um grupo da lista. */
@Composable
fun Secao(texto: String) =
    Text(texto, Modifier.padding(top = Espaco.e1).semantics { heading() }, MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)

@Composable
fun Forte(texto: String, modifier: Modifier = Modifier) = Text(texto, modifier, style = MaterialTheme.typography.titleMedium)

@Composable
fun Detalhe(texto: String, modifier: Modifier = Modifier, alinha: TextAlign? = null) =
    Text(texto, modifier, MaterialTheme.colorScheme.onSurfaceVariant, textAlign = alinha, style = MaterialTheme.typography.bodyMedium)

/** Nome em destaque com a explicação embaixo. */
@Composable
fun Rotulo(titulo: String, detalhe: String, modifier: Modifier = Modifier) =
    Column(modifier, Arrangement.spacedBy(Espaco.e1)) { Forte(titulo); Detalhe(detalhe) }

/** Tempo em algarismos estreitos de mesma largura. */
@Composable
fun Tempo(segundos: Double, modifier: Modifier = Modifier) =
    Text(rolou.hms(segundos), modifier.semantics { contentDescription = rolou.hmsFalado(segundos) }, MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)

@Composable
fun Medida(texto: String, modifier: Modifier = Modifier) =
    Text(texto, modifier, MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)

@Composable
fun Etiqueta(texto: String, icone: DrawableResource? = null, erro: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraSmall, color = if (erro) c.errorContainer else c.secondaryContainer, contentColor = if (erro) c.onErrorContainer else c.onSecondaryContainer) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            if (icone != null) Icone(icone, Modifier.size(18.dp))
            Text(texto, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** O número da pessoa na cor dela. A cor nunca vem sozinha: o nome está sempre ao lado. */
@Composable
fun SeloPessoa(pessoa: Int?) {
    val cores = LocalCoresRolou.current.pessoas
    Box(
        Modifier.defaultMinSize(28.dp, 28.dp).background(if (pessoa == null) MaterialTheme.colorScheme.outline else cores[(pessoa - 1).mod(cores.size)], MaterialTheme.shapes.extraSmall).clearAndSetSemantics { },
        Alignment.Center,
    ) { Text(pessoa?.toString() ?: "?", Modifier.padding(horizontal = 4.dp), MaterialTheme.colorScheme.background, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
}

/** Estado de tela inteira: vazio, erro ou espera. */
@Composable
fun Vazio(icone: DrawableResource, titulo: String, texto: String, modifier: Modifier = Modifier, erro: Boolean = false, acoes: @Composable () -> Unit = {}) =
    Column(modifier.fillMaxWidth().padding(Espaco.e2, Espaco.e4), Arrangement.spacedBy(Espaco.e3), Alignment.CenterHorizontally) {
        Icone(icone, Modifier.size(48.dp), if (erro) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(titulo, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Detalhe(texto, Modifier.widthIn(max = 420.dp), TextAlign.Center)
        acoes()
    }

/** Aviso dentro da tela. [acao] é o botão que resolve, quando existe um. */
@Composable
fun Recado(icone: DrawableResource, titulo: String, texto: String, erro: Boolean = false, acao: (@Composable () -> Unit)? = null) =
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.small, MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, if (erro) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline)) {
        Row(Modifier.padding(Espaco.e3), Arrangement.spacedBy(Espaco.e3)) {
            Icone(icone, cor = if (erro) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                Forte(titulo)
                Text(texto, style = MaterialTheme.typography.bodyMedium)
                acao?.invoke()
            }
        }
    }

@Composable
fun Barra(fracao: Float, descricao: String, erro: Boolean = false) = LinearProgressIndicator(
    { fracao }, Modifier.fillMaxWidth().height(8.dp).semantics { contentDescription = descricao },
    if (erro) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondaryContainer,
    gapSize = 0.dp, drawStopIndicator = {},
)

/** Alturas de 0 a 1. As [acesas] primeiras já tocaram. */
@Composable
fun Onda(alturas: List<Float>, acesas: Int, modifier: Modifier = Modifier) {
    val ligada = LocalCoresRolou.current.som
    val apagada = MaterialTheme.colorScheme.outline
    Canvas(modifier.fillMaxWidth().height(48.dp)) {
        if (alturas.isEmpty()) return@Canvas
        val passo = size.width / alturas.size
        val largura = (passo - 3.dp.toPx()).coerceAtLeast(1f)
        alturas.forEachIndexed { i, a ->
            val h = (size.height * a.coerceIn(0f, 1f)).coerceAtLeast(4.dp.toPx())
            drawRoundRect(if (i < acesas) ligada else apagada, Offset(i * passo, (size.height - h) / 2), Size(largura, h), CornerRadius(2.dp.toPx()))
        }
    }
}

private val HEXAGONO = PathParser().parsePathString(
    "M135 14.04A14 14 0 0 0 121 14.04L32.81 64.96A14 14 0 0 0 25.81 77.08L25.81 178.92A14 14 0 0 0 32.81 191.04L121 241.96A14 14 0 0 0 135 241.96L223.19 191.04A14 14 0 0 0 230.19 178.92L230.19 77.08A14 14 0 0 0 223.19 64.96Z",
).toPath()

/** O contorno do d20 da marca. */
private object Hexagono : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = Path().apply { addPath(HEXAGONO) }
        p.transform(Matrix().apply { scale(size.width / 256f, size.height / 256f) })
        return Outline.Generic(p)
    }
}

@Composable
fun BotaoDado(icone: DrawableResource, nome: String, aoTocar: () -> Unit, parado: Boolean = false) {
    val c = MaterialTheme.colorScheme
    Surface(
        aoTocar, Modifier.size(96.dp).semantics { contentDescription = nome; role = Role.Button }, shape = Hexagono,
        color = if (parado) c.surfaceContainer else c.tertiaryContainer, contentColor = if (parado) c.onSurface else c.onTertiaryContainer,
        border = if (parado) BorderStroke(4.dp, LocalCoresRolou.current.som) else BorderStroke(2.5.dp, c.onSurface),
    ) { Box(contentAlignment = Alignment.Center) { Icone(icone, Modifier.size(36.dp)) } }
}

/** Janela por cima da tela: sobe de baixo no celular, fica no meio na tela larga. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Folha(titulo: String, fecha: () -> Unit, conteudo: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    val dentro: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Espaco.e4).padding(bottom = Espaco.e2).semantics { paneTitle = titulo }, Arrangement.spacedBy(Espaco.e3)) {
            Titulo(titulo)
            conteudo()
        }
    }
    if (LocalLarga.current) Dialog(onDismissRequest = fecha) { Surface(Modifier.widthIn(max = 560.dp), MaterialTheme.shapes.large, c.surfaceContainer, content = dentro) }
    else ModalBottomSheet(fecha, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surfaceContainer, dragHandle = null, content = { dentro() })
}

/** Dois botões nas pontas: desistir à esquerda, confirmar à direita. Quebra em duas linhas com fonte grande. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun Escolhas(conteudo: @Composable RowScope.() -> Unit) =
    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(Espaco.e2), content = { conteudo() })

@Composable
private fun LinhaDeOpcao(modifier: Modifier, titulo: String, detalhe: String?, marca: @Composable () -> Unit) =
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = Espaco.e1), Arrangement.spacedBy(Espaco.e3), Alignment.CenterVertically) {
        marca()
        if (detalhe == null) Text(titulo, Modifier.weight(1f)) else Rotulo(titulo, detalhe, Modifier.weight(1f))
    }

@Composable
fun Marcar(titulo: String, marcado: Boolean, aoMudar: (Boolean) -> Unit, detalhe: String? = null, ligado: Boolean = true) =
    LinhaDeOpcao(Modifier.toggleable(marcado, ligado, Role.Checkbox, onValueChange = aoMudar), titulo, detalhe) { Checkbox(marcado, null, enabled = ligado) }

@Composable
fun Escolher(titulo: String, escolhido: Boolean, aoEscolher: () -> Unit, detalhe: String? = null, ligado: Boolean = true) =
    LinhaDeOpcao(Modifier.selectable(escolhido, ligado, Role.RadioButton, onClick = aoEscolher), titulo, detalhe) { RadioButton(escolhido, null, enabled = ligado) }

@Composable
fun Interruptor(titulo: String, detalhe: String, ligado: Boolean, aoMudar: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(ligado, role = Role.Switch, onValueChange = aoMudar).heightIn(min = 48.dp), Arrangement.spacedBy(Espaco.e3), Alignment.CenterVertically) {
        Rotulo(titulo, detalhe, Modifier.weight(1f))
        Switch(ligado, null)
    }

/** Linha inteira que abre ou faz alguma coisa. */
@Composable
fun Linha(aoTocar: () -> Unit, modifier: Modifier = Modifier, conteudo: @Composable RowScope.() -> Unit) =
    Surface(aoTocar, modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraSmall, color = Color.Transparent) {
        Row(Modifier.heightIn(min = 56.dp).padding(vertical = Espaco.e2), Arrangement.spacedBy(Espaco.e3), Alignment.CenterVertically, conteudo)
    }

@Composable
fun Campo(rotulo: String, valor: String, aoMudar: (String) -> Unit, modifier: Modifier = Modifier, ajuda: String? = null, exemplo: String? = null, erro: String? = null, teclado: KeyboardOptions = KeyboardOptions.Default, aoConfirmar: KeyboardActions = KeyboardActions.Default, secreto: Boolean = false) =
    OutlinedTextField(
        valor, aoMudar, modifier.fillMaxWidth(), label = { Text(rotulo) }, placeholder = exemplo?.let { { Text(it) } }, singleLine = true,
        supportingText = (erro ?: ajuda)?.let { { Text(it, style = MaterialTheme.typography.bodyMedium) } }, isError = erro != null, keyboardActions = aoConfirmar, shape = MaterialTheme.shapes.small,
        // O teclado de senha não aprende nem sugere o que passa por ele.
        keyboardOptions = if (secreto) KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password) else teclado,
        visualTransformation = if (secreto) PasswordVisualTransformation() else VisualTransformation.None,
    )

/** Lista que abre embaixo do campo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Seletor(rotulo: String, opcoes: List<T>, escolhida: T, nome: (T) -> String, aoEscolher: (T) -> Unit, ajuda: String? = null) {
    var aberto by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(aberto, { aberto = it }) {
        OutlinedTextField(
            nome(escolhida), {}, Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable), readOnly = true, singleLine = true,
            label = { Text(rotulo) }, supportingText = ajuda?.let { { Text(it, style = MaterialTheme.typography.bodyMedium) } }, shape = MaterialTheme.shapes.small,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(aberto) },
        )
        ExposedDropdownMenu(aberto, { aberto = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            for (o in opcoes) DropdownMenuItem({ Text(nome(o)) }, { aoEscolher(o); aberto = false }, Modifier.heightIn(min = 48.dp))
        }
    }
}
