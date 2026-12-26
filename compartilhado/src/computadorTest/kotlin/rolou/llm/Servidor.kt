package rolou.llm

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import rolou.dados.json

class Pedido(val caminho: String, val cabecalhos: Map<String, String>, val corpo: ByteArray) {
    val texto get() = corpo.decodeToString()
    val dados get() = json.parseToJsonElement(texto).jsonObject
    /** O que a pessoa mandou, nos dois formatos. */
    val pergunta get() = dados.getValue("messages").jsonArray.last().jsonObject.getValue("content").jsonPrimitive.content
}

/** Faz o papel do provedor. [atende] recebe o pedido e devolve o código e o corpo da resposta. */
class Servidor(@Volatile var espere: String? = null, @Volatile var atende: (Pedido) -> Pair<Int, String>) : AutoCloseable {
    val pedidos: MutableList<Pedido> = java.util.Collections.synchronizedList(mutableListOf())
    private val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { t ->
            val p = Pedido(t.requestURI.path, t.requestHeaders.entries.associate { it.key.lowercase() to it.value.first() }, t.requestBody.readBytes())
            pedidos += p
            val (codigo, corpo) = atende(p)
            espere?.let { t.responseHeaders.set("Retry-After", it) }
            t.sendResponseHeaders(codigo, corpo.toByteArray().size.toLong().coerceAtLeast(1))
            t.responseBody.use { it.write(corpo.toByteArray()) }
        }
        start()
    }
    val endereco = "http://127.0.0.1:${http.address.port}/v1"
    override fun close() = http.stop(0)
}

/** Resposta no formato da OpenAI, que Google e Groq também usam. */
fun comoOpenAI(conteudo: String, fim: String = "stop") = buildJsonObject {
    putJsonArray("choices") { addJsonObject { put("finish_reason", fim); putJsonObject("message") { put("role", "assistant"); put("content", conteudo) } } }
}.toString()

/** Faz o papel do Ollama com estes modelos baixados. Pedido de texto vai para [atende]. */
fun ollama(vararg modelos: String, atende: (Pedido) -> String): (Pedido) -> Pair<Int, String> = { p ->
    if (p.caminho.endsWith("/api/tags")) 200 to modelos.joinToString(",", "{\"models\":[", "]}")
    else 200 to buildJsonObject { putJsonObject("message") { put("role", "assistant"); put("content", atende(p)) }; put("done", true); put("done_reason", "stop") }.toString()
}

fun comoAnthropic(conteudo: String, fim: String = "end_turn") = buildJsonObject {
    put("stop_reason", fim)
    putJsonArray("content") {
        addJsonObject { put("type", "thinking"); put("thinking", "") }
        addJsonObject { put("type", "text"); put("text", conteudo) }
    }
}.toString()

fun objetoDe(texto: String): JsonObject = json.parseToJsonElement(texto).jsonObject
