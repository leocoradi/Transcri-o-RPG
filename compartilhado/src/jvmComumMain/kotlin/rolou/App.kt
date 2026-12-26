package rolou

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import rolou.tema.TemaRolou

@Composable
fun App() = TemaRolou(isSystemInDarkTheme()) { Text("Rolou ${OfflineRecognizerConfig().decodingMethod}") }
