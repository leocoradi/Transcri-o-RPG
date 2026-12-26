package rolou

import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.unit.dp
import java.awt.FileDialog
import java.awt.datatransfer.StringSelection
import java.awt.Frame
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun dialogo(titulo: String, modo: Int, nome: String? = null): File? {
    val d = FileDialog(null as Frame?, titulo, modo)
    d.file = nome
    d.isVisible = true
    return d.files.firstOrNull()
}

@Composable
actual fun escolheAudio(escolheu: (AudioExterno) -> Unit): () -> Unit = { dialogo("Escolha o áudio", FileDialog.LOAD)?.let { escolheu(AudioDoComputador(it)) } }

@Composable
actual fun salvaArquivo(salvou: (Boolean) -> Unit): (String, String, ByteArray) -> Unit {
    val escopo = rememberCoroutineScope()
    return remember {
        { nome, _, conteudo ->
            dialogo("Salvar", FileDialog.SAVE, nome)?.let { f ->
                escopo.launch { salvou(withContext(Dispatchers.IO) { try { f.writeBytes(conteudo); true } catch (e: IOException) { false } }) }
            }
        }
    }
}

// O macOS pergunta sozinho na primeira vez; Windows e Linux liberam por padrão.
@Composable
actual fun comMicrofone(negou: () -> Unit, comeca: () -> Unit): () -> Unit = comeca

@Composable
actual fun BoxScope.Rolagem(lista: LazyListState) {
    val cor = MaterialTheme.colorScheme.outline
    VerticalScrollbar(
        rememberScrollbarAdapter(lista), Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        style = ScrollbarStyle(48.dp, 8.dp, CircleShape, 200, cor, MaterialTheme.colorScheme.onSurfaceVariant),
    )
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
actual fun paraCopiar(texto: String) = ClipEntry(StringSelection(texto))
