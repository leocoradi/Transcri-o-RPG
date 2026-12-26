package rolou.tema

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Todos os papéis são definidos: o que faltasse cairia no roxo padrão do Material 3. Os "Fixed" pedem material3 1.9 ou mais novo.
internal val EsquemaClaro = lightColorScheme(
    primary = Color(0xFF223F86),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD5DFFA),
    onPrimaryContainer = Color(0xFF14275A),
    inversePrimary = Color(0xFF9DB7F5),
    secondary = Color(0xFF4B5875),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE2EE),
    onSecondaryContainer = Color(0xFF10182B),
    tertiary = Color(0xFF855300),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFBE3D),
    onTertiaryContainer = Color(0xFF10182B),
    background = Color(0xFFEEF1F5),
    onBackground = Color(0xFF10182B),
    surface = Color(0xFFEEF1F5),
    onSurface = Color(0xFF10182B),
    surfaceVariant = Color(0xFFDCE2EE),
    onSurfaceVariant = Color(0xFF4B5875),
    surfaceTint = Color(0xFF223F86),
    inverseSurface = Color(0xFF18213A),
    inverseOnSurface = Color(0xFFE8ECF5),
    error = Color(0xFFB4232A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFADCDC),
    onErrorContainer = Color(0xFF5C0F14),
    outline = Color(0xFF6B7894),
    outlineVariant = Color(0xFFC3CBDA),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFDCE2EE),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    primaryFixed = Color(0xFFD5DFFA),
    primaryFixedDim = Color(0xFF9DB7F5),
    onPrimaryFixed = Color(0xFF14275A),
    onPrimaryFixedVariant = Color(0xFF14275A),
    secondaryFixed = Color(0xFFDCE2EE),
    secondaryFixedDim = Color(0xFFC3CBDA),
    onSecondaryFixed = Color(0xFF10182B),
    onSecondaryFixedVariant = Color(0xFF10182B),
    tertiaryFixed = Color(0xFFFFBE3D),
    tertiaryFixedDim = Color(0xFFFFBE3D),
    onTertiaryFixed = Color(0xFF10182B),
    onTertiaryFixedVariant = Color(0xFF10182B),
)

internal val EsquemaEscuro = darkColorScheme(
    primary = Color(0xFF9DB7F5),
    onPrimary = Color(0xFF0B1D4D),
    primaryContainer = Color(0xFF223F86),
    onPrimaryContainer = Color(0xFFDCE6FF),
    inversePrimary = Color(0xFF223F86),
    secondary = Color(0xFFA3AEC6),
    onSecondary = Color(0xFF18213A),
    secondaryContainer = Color(0xFF2A3553),
    onSecondaryContainer = Color(0xFFE8ECF5),
    tertiary = Color(0xFFFFBE3D),
    onTertiary = Color(0xFF10182B),
    tertiaryContainer = Color(0xFFFFBE3D),
    onTertiaryContainer = Color(0xFF10182B),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFE8ECF5),
    surface = Color(0xFF0B1120),
    onSurface = Color(0xFFE8ECF5),
    surfaceVariant = Color(0xFF2A3553),
    onSurfaceVariant = Color(0xFFA3AEC6),
    surfaceTint = Color(0xFF9DB7F5),
    inverseSurface = Color(0xFFEEF1F5),
    inverseOnSurface = Color(0xFF10182B),
    error = Color(0xFFFFB3AE),
    onError = Color(0xFF5C0F14),
    errorContainer = Color(0xFF7A1C22),
    onErrorContainer = Color(0xFFFFDAD8),
    outline = Color(0xFF7C88A5),
    outlineVariant = Color(0xFF303B5A),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF2A3553),
    surfaceDim = Color(0xFF0B1120),
    surfaceContainerLowest = Color(0xFF0B1120),
    surfaceContainerLow = Color(0xFF18213A),
    surfaceContainer = Color(0xFF18213A),
    surfaceContainerHigh = Color(0xFF18213A),
    surfaceContainerHighest = Color(0xFF18213A),
    primaryFixed = Color(0xFFD5DFFA),
    primaryFixedDim = Color(0xFF9DB7F5),
    onPrimaryFixed = Color(0xFF14275A),
    onPrimaryFixedVariant = Color(0xFF14275A),
    secondaryFixed = Color(0xFFDCE2EE),
    secondaryFixedDim = Color(0xFFC3CBDA),
    onSecondaryFixed = Color(0xFF10182B),
    onSecondaryFixedVariant = Color(0xFF10182B),
    tertiaryFixed = Color(0xFFFFBE3D),
    tertiaryFixedDim = Color(0xFFFFBE3D),
    onTertiaryFixed = Color(0xFF10182B),
    onTertiaryFixedVariant = Color(0xFF10182B),
)

/** Cores sem papel equivalente no Material 3. */
@Immutable
class CoresRolou(
    /** Onda, trecho tocando e barras do símbolo. Só para formas: contraste de 3:1. */
    val som: Color,
    /** Pessoa 1 a Pessoa 8, sempre junto do número ou do nome. */
    val pessoas: List<Color>,
)

internal val ExtrasClaro = CoresRolou(
    som = Color(0xFFB36A00),
    pessoas = listOf(
        Color(0xFF1C1BA0), Color(0xFF720406), Color(0xFF277750), Color(0xFFBB2D8C),
        Color(0xFF055959), Color(0xFF535B06), Color(0xFF8949D0), Color(0xFF383838),
    ),
)

internal val ExtrasEscuro = CoresRolou(
    som = Color(0xFFFFBE3D),
    pessoas = listOf(
        Color(0xFF8DA7F7), Color(0xFFF25914), Color(0xFF169F65), Color(0xFFD37FAF),
        Color(0xFF49E0FE), Color(0xFFF1DF88), Color(0xFFA071FC), Color(0xFFC8BBB1),
    ),
)

val LocalCoresRolou = staticCompositionLocalOf { ExtrasClaro }
