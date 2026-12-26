package rolou

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import java.awt.FileDialog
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
