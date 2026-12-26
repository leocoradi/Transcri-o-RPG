package rolou.tema

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import rolou.recursos.Res
import rolou.recursos.archivo

/** Uma fonte variável, três larguras: 125 em títulos, 100 em texto, 75 em tempos e etiquetas. */
@Composable
private fun archivo(largura: Float, vararg pesos: Int) = FontFamily(
    pesos.map { Font(Res.font.archivo, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it), FontVariation.width(largura))) },
)

// Animated mede as letras sem arredondar. No modo padrão, o Android 8 erra a largura de E e P e escreve "E ncerrar".
private fun estilo(familia: FontFamily, peso: Int, tamanho: Int, linha: Int) =
    TextStyle(fontFamily = familia, fontWeight = FontWeight(peso), fontSize = tamanho.sp, lineHeight = linha.sp, textMotion = TextMotion.Animated)

@Composable
internal fun tipografiaRolou(): Typography {
    val titulo = archivo(125f, 700, 800)
    val texto = archivo(100f, 400, 600)
    val estreita = archivo(75f, 600)
    // tnum: algarismos de mesma largura, para o tempo não tremer enquanto grava.
    // O espaço da largura 75 é tão curto que "1 pessoa" parecia uma palavra só: as letras ganham 3% de folga.
    fun etiqueta(tamanho: Int, linha: Int) = estilo(estreita, 600, tamanho, linha).copy(fontFeatureSettings = "tnum", letterSpacing = 0.03.em)
    return Typography(
        displayLarge = estilo(titulo, 800, 48, 56),
        displayMedium = estilo(titulo, 800, 40, 48),
        displaySmall = estilo(titulo, 800, 34, 40),
        headlineLarge = estilo(titulo, 800, 28, 36),
        headlineMedium = estilo(titulo, 800, 24, 32),
        headlineSmall = estilo(titulo, 700, 20, 28),
        titleLarge = estilo(titulo, 700, 18, 24),
        titleMedium = estilo(texto, 600, 17, 24),
        titleSmall = estilo(texto, 600, 15, 20),
        bodyLarge = estilo(texto, 400, 17, 26),
        bodyMedium = estilo(texto, 400, 15, 22),
        bodySmall = estilo(texto, 400, 13, 18),
        labelLarge = estilo(texto, 600, 15, 20),
        labelMedium = etiqueta(15, 20),
        labelSmall = etiqueta(13, 16),
    )
}
