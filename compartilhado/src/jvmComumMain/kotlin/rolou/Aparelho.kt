package rolou

import java.io.File
import javax.crypto.SecretKey
import kotlinx.coroutines.flow.StateFlow
import rolou.audio.Bateria
import rolou.audio.Microfone
import rolou.audio.Saida

/** Trabalho longo, que precisa continuar com a tela apagada. */
sealed interface Trabalho {
    /** [segundos] já gravados quando este estado começou. */
    data class Gravando(val pausado: Boolean, val segundos: Double) : Trabalho
    /** [fracao] de 0 a 1, em passos de 1%. */
    data class Processando(val texto: String, val fracao: Float) : Trabalho
}

/** O que cada sistema faz do seu jeito. Android e computador têm uma versão cada um. */
interface Aparelho {
    /** Pasta que só o app enxerga. */
    val pasta: File
    val bateria: Bateria
    val internet: StateFlow<Boolean>
    /** Quantos núcleos usar nos modelos. */
    val fios: Int
    fun microfone(): Microfone
    fun saida(): Saida
    /** Se dá para usar uma LLM que roda aqui mesmo, pelo Ollama. */
    val temOllama: Boolean get() = false
    /** O que a pessoa pode fazer enquanto o app trabalha. */
    val dicaDeTela: String get() = "Pode apagar a tela."
    /** Mantém o app vivo enquanto houver trabalho; null quando acaba. */
    fun trabalho(t: Trabalho?)
    /** Aviso que precisa ser notado com a tela apagada. */
    fun alerta(titulo: String, texto: String)
    /** A chave AES que fica no cofre do sistema e cifra as chaves de API. Só é criada quando [cria]. Falha se o cofre não abrir. */
    fun chaveMestra(cria: Boolean): SecretKey
}

/** Um arquivo de áudio que a pessoa escolheu. */
interface AudioExterno {
    val nome: String
    /** Entrega o som em mono de 16 kHz, aos pedaços, com a fração já lida (de 0 a 1). */
    fun decodifica(recebe: (ShortArray, Float) -> Unit)
}
