package rolou.computador

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import rolou.App

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Rolou") { App() }
}
