package rolou.rede

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** O servidor respondeu com erro. Guarda só o código: o corpo da resposta pode repetir o que foi enviado. */
class RespostaRuim(val codigo: Int) : IOException("O servidor respondeu $codigo") {
    /** Vale tentar de novo: limite de uso ou problema passageiro do lado deles. */
    val passageira get() = codigo == 429 || codigo == 408 || codigo >= 500
}

internal fun conecta(endereco: String, cabecalhos: Map<String, String> = emptyMap(), semResposta: Int = 30_000): HttpURLConnection =
    (URL(endereco).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = semResposta
        cabecalhos.forEach(::setRequestProperty)
    }

/** Repete o que falhou por queda de rede ou erro passageiro, esperando 1, 2, 4… s entre as tentativas. */
internal fun <T> insiste(vezes: Int = 5, espera: Long = 1000, faz: () -> T): T {
    for (i in 0 until vezes - 1) {
        try {
            return faz()
        } catch (e: IOException) {
            if (e is RespostaRuim && !e.passageira) throw e
            Thread.sleep(espera shl i)
        }
    }
    return faz()
}
