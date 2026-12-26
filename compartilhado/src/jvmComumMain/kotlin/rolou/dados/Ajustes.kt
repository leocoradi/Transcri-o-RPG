package rolou.dados

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import rolou.llm.Funcao
import rolou.llm.Uso

enum class Motor { Preciso, Rapido, Api }

/** [ligadas] são as funções de LLM que a pessoa quis; [usos] diz com qual chave e modelo cada função sai do aparelho. */
@Serializable
data class Ajustes(val motor: Motor = Motor.Preciso, val ligadas: Set<Funcao> = emptySet(), val usos: Map<Funcao, Uso> = emptyMap())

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
