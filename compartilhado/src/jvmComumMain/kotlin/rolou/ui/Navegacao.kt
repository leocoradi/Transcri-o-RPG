package rolou.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
sealed interface Tela {
    @Serializable data object Sessoes : Tela
    @Serializable data object Campanhas : Tela
    @Serializable data object Ajustes : Tela
    @Serializable data object Nova : Tela
    @Serializable data object Gravando : Tela
    @Serializable data class Sessao(val id: String) : Tela
    @Serializable data class Revisao(val id: String) : Tela
    @Serializable data class Campanha(val id: String) : Tela
}

/** Pilha de telas. A primeira é sempre uma das três do menu. */
class Navegacao(inicio: List<Tela> = listOf(Tela.Sessoes)) {
    var pilha by mutableStateOf(inicio)
        private set
    val topo get() = pilha.last()
    val raiz get() = pilha.first()

    fun menu(t: Tela) { pilha = listOf(t) }
    fun abre(t: Tela) { pilha = pilha + t }
    /** Troca o que está aberto ao lado da lista. */
    fun mostra(t: Tela) { pilha = listOf(raiz, t) }
    fun volta() { if (pilha.size > 1) pilha = pilha.dropLast(1) }

    companion object {
        val Guarda = Saver<Navegacao, String>({ Json.encodeToString(it.pilha) }, { Navegacao(Json.decodeFromString(it)) })
    }
}
