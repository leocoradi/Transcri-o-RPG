package rolou.tema

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

@Composable
fun TemaRolou(escuro: Boolean = isSystemInDarkTheme(), conteudo: @Composable () -> Unit) {
    CompositionLocalProvider(LocalCoresRolou provides if (escuro) ExtrasEscuro else ExtrasClaro) {
        MaterialTheme(
            colorScheme = if (escuro) EsquemaEscuro else EsquemaClaro,
            shapes = Formas,
            typography = tipografiaRolou(),
            content = conteudo,
        )
    }
}
