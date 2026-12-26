package rolou.dados

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

enum class Motor { Preciso, Rapido, Api }

@Serializable
data class Ajustes(val motor: Motor = Motor.Preciso)

class GuardaAjustes(private val arquivo: File) {
    // Ajuste que não abre volta ao padrão: nada aqui é trabalho que a pessoa perderia.
    private val _atuais = MutableStateFlow(runCatching { json.decodeFromString<Ajustes>(arquivo.readText()) }.getOrDefault(Ajustes()))
    val atuais: StateFlow<Ajustes> = _atuais.asStateFlow()

    @Synchronized
    fun muda(como: (Ajustes) -> Ajustes) {
        val novos = como(_atuais.value)
        arquivo.gravaInteiro(json.encodeToString(novos))
        _atuais.value = novos
    }
}
