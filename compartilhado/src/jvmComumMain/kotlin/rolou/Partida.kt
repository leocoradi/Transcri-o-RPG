package rolou

import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Abre o app numa thread de trabalho, porque ler as sessões pode demorar, e guarda o erro para a tela oferecer outra tentativa. */
class Partida(private val cria: () -> Rolou) {
    private val _estado = MutableStateFlow<Result<Rolou>?>(null)
    val estado: StateFlow<Result<Rolou>?> = _estado.asStateFlow()

    init { tenta() }

    fun tenta() {
        _estado.value = null
        thread(name = "partida") { _estado.value = runCatching(cria) }
    }
}
