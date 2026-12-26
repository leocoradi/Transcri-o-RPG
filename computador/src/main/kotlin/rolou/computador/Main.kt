package rolou.computador

import ai.onnxruntime.OrtEnvironment
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Dimension
import javax.imageio.ImageIO
import rolou.AparelhoComputador
import rolou.App
import rolou.Partida
import rolou.Rolou
import rolou.semTelemetria
import rolou.tema.TemaRolou
import rolou.ui.Botao
import rolou.ui.Escolhas
import rolou.ui.Folha
import rolou.ui.LocalLarga
import rolou.ui.Tipo

private val ICONE = BitmapPainter(ImageIO.read(Partida::class.java.getResource("/rolou.png")).toComposeImageBitmap())

fun main() {
    semTelemetria()
    // Duas bibliotecas trazem o ONNX Runtime; no Windows, a primeira carregada serve às duas, e só esta tem tudo.
    OrtEnvironment.getEnvironment()
    val partida = Partida { Rolou(AparelhoComputador()) }
    application {
        var saindo by remember { mutableStateOf(false) }
        val rolou = { partida.estado.value?.getOrNull() }
        // Transcrição pela metade continua do mesmo ponto na próxima vez; gravação precisa ser encerrada antes de sair.
        Window(
            { if (rolou()?.gravacao?.value == null) exitApplication() else saindo = true },
            rememberWindowState(size = DpSize(1180.dp, 780.dp)), title = "Rolou", icon = ICONE,
        ) {
            window.minimumSize = Dimension(400, 560)
            App(partida)
            if (saindo) TemaRolou(isSystemInDarkTheme()) {
                CompositionLocalProvider(LocalLarga provides true) {
                    Folha("Encerrar a gravação e sair?", { saindo = false }) {
                        Text("O que foi gravado até agora fica salvo neste computador.")
                        Escolhas {
                            Botao("Continuar gravando", { saindo = false }, tipo = Tipo.Texto)
                            Botao("Encerrar e sair", { rolou()?.gravacao?.value?.gravador?.encerra(); exitApplication() })
                        }
                    }
                }
            }
        }
    }
}
