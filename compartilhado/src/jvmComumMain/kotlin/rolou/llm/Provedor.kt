package rolou.llm

import java.net.SocketTimeoutException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import rolou.dados.json
import rolou.rede.pede

/** Um modelo e o preço em dólar: por milhão de tokens que entram e saem, ou por hora de áudio (só [entrada]). */
class Sugestao(val modelo: String, val entrada: Double, val saida: Double = 0.0)

/** Os provedores que o app conhece, com o modelo sugerido e os preços de dezembro de 2026. A pessoa pode trocar os dois. */
enum class Provedor(val nome: String, val comArtigo: String, val endereco: String, val texto: Sugestao, val audio: Sugestao? = null) {
    OpenAI("OpenAI", "a OpenAI", "https://api.openai.com/v1", Sugestao("gpt-6.2-sol", 2.0, 10.0), Sugestao("gpt-transcribe", 0.27)),
    Anthropic("Anthropic", "a Anthropic", "https://api.anthropic.com/v1", Sugestao("claude-opus-5-6", 4.0, 20.0)),
    Google("Google", "o Google", "https://generativelanguage.googleapis.com/v1beta/openai", Sugestao("gemini-3.8-flash", 1.5, 7.5)),
    Groq("Groq", "a Groq", "https://api.groq.com/openai/v1", Sugestao("openai/gpt-oss-120b", 0.33, 0.71), Sugestao("whisper-large-v3-turbo", 0.04));

    /** null quando o provedor não faz esta função. */
    fun sugere(f: Funcao) = if (f == Funcao.Audio) audio else texto
}

/** A resposta veio, mas cortada ou fora do formato. Uma parte menor costuma resolver. */
class RespostaInutil(motivo: String) : Exception("A resposta não serve: $motivo")

/** O filtro de conteúdo do provedor barrou o texto. */
class Recusa : Exception("O provedor recusou o texto")

/** O pedido foi e a resposta não veio. Pode ter sido cobrado, então repetir é decisão da pessoa. */
class SemResposta : Exception("O provedor não respondeu")

/** Fala com um provedor, com a chave já aberta. [endereco] muda só nos testes. */
class Conta(val provedor: Provedor, private val segredo: String, private val endereco: String = provedor.endereco) {
    private val eAnthropic = provedor == Provedor.Anthropic
    internal val cabecalhos = if (eAnthropic) mapOf("x-api-key" to segredo, "anthropic-version" to "2026-10-21") else mapOf("Authorization" to "Bearer $segredo")

    /** Pede a lista de modelos, que não custa nada, para saber se o provedor aceita a chave. */
    fun confere() { pede("$endereco/models", cabecalhos) }

    internal fun envia(caminho: String, corpo: ByteArray, tipo: String = "application/json", semResposta: Int) = pede(endereco + caminho, cabecalhos, corpo, tipo, semResposta)

    /** Uma pergunta com resposta em JSON, no formato de [esquema]. */
    fun pergunta(modelo: String, instrucao: String, texto: String, esquema: JsonObject, saida: Int = SAIDA_MAXIMA): JsonObject {
        val corpo = buildJsonObject {
            put("model", modelo)
            if (eAnthropic) {
                put("max_tokens", saida)
                put("system", instrucao)
                putJsonObject("output_config") { putJsonObject("format") { put("type", "json_schema"); put("schema", esquema) } }
            } else {
                put("max_completion_tokens", saida)
                // Sem isto, a OpenAI pode guardar a conversa no painel dela, conforme o ajuste da conta da pessoa.
                if (provedor == Provedor.OpenAI) put("store", false)
                putJsonObject("response_format") { put("type", "json_schema"); putJsonObject("json_schema") { put("name", "resposta"); put("strict", true); put("schema", esquema) } }
            }
            putJsonArray("messages") {
                if (!eAnthropic) addJsonObject { put("role", "system"); put("content", instrucao) }
                addJsonObject { put("role", "user"); put("content", texto) }
            }
        }
        // shortcut: a resposta vem inteira no fim, receber aos poucos se conexões paradas por minutos caírem no celular.
        val resposta = try {
            envia(if (eAnthropic) "/messages" else "/chat/completions", corpo.toString().toByteArray(), semResposta = CINCO_MINUTOS)
        } catch (e: SocketTimeoutException) {
            throw SemResposta()
        }
        try {
            val r = json.parseToJsonElement(resposta).jsonObject
            val escolha = if (eAnthropic) r else r.getValue("choices").jsonArray.first().jsonObject
            when (val fim = escolha[if (eAnthropic) "stop_reason" else "finish_reason"]?.jsonPrimitive?.contentOrNull) {
                "end_turn", "stop" -> {}
                "refusal", "content_filter" -> throw Recusa()
                else -> throw RespostaInutil("$fim")
            }
            val dito = if (eAnthropic) escolha.getValue("content").jsonArray.map { it.jsonObject }.last { it["type"]?.jsonPrimitive?.content == "text" }.getValue("text")
            else escolha.getValue("message").jsonObject.getValue("content")
            return json.parseToJsonElement(dito.jsonPrimitive.content).jsonObject
        } catch (e: IllegalArgumentException) {
            throw RespostaInutil("fora do formato")
        } catch (e: NoSuchElementException) {
            throw RespostaInutil("fora do formato")
        }
    }
}

internal const val SAIDA_MAXIMA = 16_000
private const val CINCO_MINUTOS = 300_000

/** Objeto JSON com estes campos, todos obrigatórios: é o que os provedores aceitam no modo estrito. */
internal fun objeto(vararg campos: Pair<String, JsonObject>) = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") { campos.forEach { (nome, tipo) -> put(nome, tipo) } }
    put("required", JsonArray(campos.map { JsonPrimitive(it.first) }))
    put("additionalProperties", false)
}

internal fun lista(de: JsonObject, descricao: String) = buildJsonObject { put("type", "array"); put("description", descricao); put("items", de) }
internal val TEXTO = buildJsonObject { put("type", "string") }
internal val INTEIRO = buildJsonObject { put("type", "integer") }
