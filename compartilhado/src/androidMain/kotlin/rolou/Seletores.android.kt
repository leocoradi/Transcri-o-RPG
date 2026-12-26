package rolou

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalContext
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun escolheAudio(escolheu: (AudioExterno) -> Unit): () -> Unit {
    val contexto = LocalContext.current.applicationContext
    val abre = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) escolheu(AudioDoAndroid(contexto, uri, nomeDe(contexto, uri)))
    }
    // Alguns gravadores salvam m4a como vídeo.
    return { abre.launch(arrayOf("audio/*", "video/mp4", "video/3gpp", "application/ogg")) }
}

private fun nomeDe(contexto: Context, uri: Uri): String =
    contexto.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }
        ?.substringBeforeLast('.')?.ifBlank { null } ?: "Áudio importado"

@Composable
actual fun salvaArquivo(salvou: (Boolean) -> Unit): (String, String, ByteArray) -> Unit {
    val contexto = LocalContext.current.applicationContext
    val escopo = rememberCoroutineScope()
    var pendente by remember { mutableStateOf<Pair<String, ByteArray>?>(null) }
    val cria = rememberLauncherForActivityResult(CriaDocumento { pendente?.first ?: "application/octet-stream" }) { uri ->
        val bytes = pendente?.second
        pendente = null
        if (uri != null && bytes != null) escopo.launch {
            salvou(
                withContext(Dispatchers.IO) {
                    try {
                        contexto.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } != null
                    } catch (e: IOException) {
                        false
                    }
                },
            )
        }
    }
    return { nome, tipo, conteudo ->
        pendente = tipo to conteudo
        cria.launch(nome)
    }
}

/** O contrato pronto fixa o tipo do arquivo na criação da tela, e aqui ele muda com o formato escolhido. */
private class CriaDocumento(private val tipo: () -> String) : androidx.activity.result.contract.ActivityResultContract<String, Uri?>() {
    override fun createIntent(context: Context, input: String) = ActivityResultContracts.CreateDocument(tipo()).createIntent(context, input)
    override fun parseResult(resultCode: Int, intent: android.content.Intent?): Uri? = intent.takeIf { resultCode == android.app.Activity.RESULT_OK }?.data
}

@Composable
actual fun comMicrofone(negou: () -> Unit, comeca: () -> Unit): () -> Unit {
    val contexto = LocalContext.current
    val pede = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r[Manifest.permission.RECORD_AUDIO] != false) comeca() else negou()
    }
    return {
        // Sem a permissão de notificação a gravação funciona, mas os avisos de bateria e espaço não aparecem.
        val faltam = listOfNotNull(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 },
        ).filter { contexto.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (faltam.isEmpty()) comeca() else pede.launch(faltam.toTypedArray())
    }
}

@Composable
actual fun BoxScope.Rolagem(lista: LazyListState) = Unit

actual fun paraCopiar(texto: String) = ClipEntry(ClipData.newPlainText("Rolou", texto))
