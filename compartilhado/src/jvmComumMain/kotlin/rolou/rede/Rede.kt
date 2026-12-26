package rolou.rede

import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/** O servidor respondeu com erro. Guarda só o código: o corpo da resposta pode repetir o que foi enviado. */
class RespostaRuim(val codigo: Int, val espera: Long = 0) : IOException("O servidor respondeu $codigo") {
    /** Vale tentar de novo: limite de uso ou problema passageiro do lado deles. */
    val passageira get() = codigo == 429 || codigo == 408 || codigo >= 500
}

internal fun conecta(endereco: String, cabecalhos: Map<String, String> = emptyMap(), semResposta: Int = 30_000): HttpURLConnection =
    (URL(endereco).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = semResposta
        cabecalhos.forEach(::setRequestProperty)
    }

/** Pede ou, com [corpo], envia, e devolve o texto da resposta. [abriu] recebe a conexão, para quem quiser desistir no meio. */
internal fun pede(endereco: String, cabecalhos: Map<String, String>, corpo: ByteArray? = null, tipo: String = "application/json", semResposta: Int = 30_000, abriu: (HttpURLConnection) -> Unit = {}): String {
    val c = conecta(endereco, cabecalhos, semResposta).also(abriu)
    try {
        // Os cabeçalhos levam a chave: seguir um desvio a entregaria a outro servidor.
        c.instanceFollowRedirects = false
        if (corpo != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", tipo)
            // Com o tamanho fixo o Java não repete o envio por conta própria, o que cobraria duas vezes.
            c.setFixedLengthStreamingMode(corpo.size)
        }
        // Separa "não chegou lá" de "chegou e não respondeu": só o segundo pode ter sido cobrado.
        try { c.connect() } catch (e: SocketTimeoutException) { throw ConnectException("O servidor não atendeu") }
        if (corpo != null) c.outputStream.use { it.write(corpo) }
        if (c.responseCode !in 200..299) throw RespostaRuim(c.responseCode, ((c.getHeaderField("Retry-After")?.toDoubleOrNull() ?: 0.0) * 1000).toLong())
        return c.inputStream.use { it.readBytes().decodeToString() }
    } finally {
        c.disconnect()
    }
}

private const val ESPERA_MAXIMA = 90_000L

/** Repete o que falhou por queda de rede ou erro passageiro, esperando 1, 2, 4… s ou o que o servidor pedir. */
internal fun <T> insiste(vezes: Int = 5, espera: Long = 1000, segue: () -> Boolean = { true }, faz: () -> T): T {
    for (i in 0 until vezes - 1) {
        try {
            return faz()
        } catch (e: IOException) {
            val pedida = (e as? RespostaRuim)?.espera ?: 0
            if (e is RespostaRuim && !e.passageira || pedida > ESPERA_MAXIMA) throw e
            val ate = System.nanoTime() + maxOf(pedida, espera shl i) * 1_000_000
            while (segue() && System.nanoTime() < ate) Thread.sleep(minOf(espera, 100))
            if (!segue()) throw e
        }
    }
    return faz()
}
