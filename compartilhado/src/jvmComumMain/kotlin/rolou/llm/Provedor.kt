package rolou.llm

import java.net.HttpURLConnection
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
import rolou.rede.RespostaRuim
import rolou.rede.pede

/** Um modelo e o preço em dólar: por milhão de tokens que entram e saem, ou por hora de áudio (só [entrada]). */
class Sugestao(val modelo: String, val entrada: Double, val saida: Double = 0.0)

/**
 * Os provedores que o app conhece, com o modelo sugerido e os preços de dezembro de 2026. A pessoa pode trocar os dois.
 * [aviso] é o que ela precisa saber antes de mandar o texto para lá.
 */
enum class Provedor(val nome: String, val comArtigo: String, val endereco: String, val texto: Sugestao, val audio: Sugestao? = null, val aviso: String? = null) {
    OpenAI("OpenAI", "a OpenAI", "https://api.openai.com/v1", Sugestao("gpt-6.2-sol", 2.0, 10.0), Sugestao("gpt-transcribe", 0.27)),
    Anthropic("Anthropic", "a Anthropic", "https://api.anthropic.com/v1", Sugestao("claude-opus-5-6", 4.0, 20.0)),
    Google("Google", "o Google", "https://generativelanguage.googleapis.com/v1beta/openai", Sugestao("gemini-3.8-flash", 1.5, 7.5), aviso = "No plano grátis, o Google usa o texto para melhorar os produtos dele, e gente da equipe pode ler."),
    Groq("Groq", "a Groq", "https://api.groq.com/openai/v1", Sugestao("openai/gpt-oss-120b", 0.33, 0.71), Sugestao("whisper-large-v3-turbo", 0.04)),
    NVIDIA(
        "NVIDIA", "a NVIDIA", "https://integrate.api.nvidia.com/v1", Sugestao("nvidia/nemotron-3.5-super-vl-120b-a12b", 0.0),
        aviso = "O acesso grátis é para teste: a NVIDIA guarda o texto por 30 dias, pode usar para melhorar os modelos dela e pede que não haja dados pessoais.",
    ),
    /** Um modelo que roda no próprio computador, dentro do Ollama. Não tem chave nem custo. */
    // shortcut: só o endereço padrão do Ollama, virar campo na tela quando alguém usar outra porta ou outra máquina.
    Local("Neste computador", "o Ollama", "http://127.0.0.1:11434", Sugestao("qwen4", 0.0));

    /** Quantas letras vão de cada vez, no máximo. No computador as partes são menores: cada uma demora mais e ocupa memória. */
    internal val porParte get() = if (this == Local) 20_000 else Int.MAX_VALUE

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
    private val eLocal = provedor == Provedor.Local
    internal val cabecalhos = when {
        eLocal -> emptyMap()
        eAnthropic -> mapOf("x-api-key" to segredo, "anthropic-version" to "2026-10-21")
        else -> mapOf("Authorization" to "Bearer $segredo")
    }
    @Volatile private var conexao: HttpURLConnection? = null

    /** Pergunta algo que não custa nada, para saber se o provedor aceita a chave. */
    fun confere() {
        if (provedor == Provedor.NVIDIA) {
            // A lista de modelos dela é pública: só um pedido de verdade mostra se a chave serve.
            val oi = buildJsonObject { put("model", provedor.texto.modelo); put("max_tokens", 1); putJsonArray("messages") { addJsonObject { put("role", "user"); put("content", "oi") } } }
            envia("/chat/completions", oi.toString().toByteArray(), semResposta = 30_000)
        } else pede("$endereco/models", cabecalhos)
    }

    /** Desiste do pedido que está no ar. */
    fun larga() { conexao?.disconnect() }

    /** O Ollama repassa aos servidores dele, sem avisar, o texto dos modelos "cloud". Só passa modelo que roda neste computador. */
    private fun confereQueEstaAqui(modelo: String) {
        val modelos = json.parseToJsonElement(pede("$endereco/api/tags", cabecalhos)).jsonObject["models"] as? JsonArray
        val nomes = listOf(modelo, "$modelo:latest")
        val esta = modelos.orEmpty().map { it.jsonObject }.any { m -> m.keys.none { it.startsWith("remote_") } && nomes.any { it.equals(m["name"]?.jsonPrimitive?.content, ignoreCase = true) } }
        if (!esta || modelo.endsWith("cloud", ignoreCase = true)) throw RespostaRuim(404)
    }

    internal fun envia(caminho: String, corpo: ByteArray, tipo: String = "application/json", semResposta: Int) = pede(endereco + caminho, cabecalhos, corpo, tipo, semResposta) { conexao = it }

    /** Uma pergunta com resposta em JSON, no formato de [esquema]. */
    fun pergunta(modelo: String, instrucao: String, texto: String, esquema: JsonObject, saida: Int = SAIDA_MAXIMA): JsonObject {
        if (eLocal) confereQueEstaAqui(modelo)
        val eNvidia = provedor == Provedor.NVIDIA
        // Estes dois só obrigam a resposta a caber no formato: o que entra em cada campo, o modelo precisa ler no pedido.
        val instrucoes = if (eLocal || eNvidia) "$instrucao\n\nResponda só com um JSON que siga este esquema:\n$esquema" else instrucao
        val corpo = buildJsonObject {
            put("model", modelo)
            when {
                eAnthropic -> {
                    put("max_tokens", saida)
                    put("system", instrucoes)
                    putJsonObject("output_config") { putJsonObject("format") { put("type", "json_schema"); put("schema", esquema) } }
                }
                eLocal -> {
                    put("stream", false)
                    put("think", false)
                    put("format", esquema)
                    // O contexto normal do Ollama é de 4 mil tokens, e há versões que cortam o começo do texto sem avisar.
                    put("truncate", false)
                    // Os dois últimos: cada modelo traz os seus, feitos para conversa solta, e aqui o texto só pode repetir o que foi dito.
                    putJsonObject("options") { put("num_ctx", CONTEXTO_LOCAL); put("num_predict", minOf(saida, SAIDA_LOCAL)); put("temperature", 0.3); put("presence_penalty", 0) }
                }
                else -> {
                    put(if (eNvidia) "max_tokens" else "max_completion_tokens", saida)
                    // Pensando antes, o Nemotron pode gastar a resposta inteira ou sair do formato.
                    if (eNvidia) put("reasoning_effort", "none")
                    // Sem isto, a OpenAI pode guardar a conversa no painel dela, conforme o ajuste da conta da pessoa.
                    if (provedor == Provedor.OpenAI) put("store", false)
                    putJsonObject("response_format") { put("type", "json_schema"); putJsonObject("json_schema") { put("name", "resposta"); put("strict", true); put("schema", esquema) } }
                }
            }
            putJsonArray("messages") {
                if (!eAnthropic) addJsonObject { put("role", "system"); put("content", instrucoes) }
                addJsonObject { put("role", "user"); put("content", texto) }
            }
        }
        // shortcut: a resposta vem inteira no fim, receber aos poucos se conexões paradas por minutos caírem no celular.
        val resposta = try {
            envia(when { eAnthropic -> "/messages"; eLocal -> "/api/chat"; else -> "/chat/completions" }, corpo.toString().toByteArray(), semResposta = if (eLocal) UMA_HORA else CINCO_MINUTOS)
        } catch (e: SocketTimeoutException) {
            throw SemResposta()
        }
        try {
            val r = json.parseToJsonElement(resposta).jsonObject
            val escolha = if (eAnthropic || eLocal) r else r.getValue("choices").jsonArray.first().jsonObject
            when (val fim = escolha[when { eAnthropic -> "stop_reason"; eLocal -> "done_reason"; else -> "finish_reason" }]?.jsonPrimitive?.contentOrNull) {
                "end_turn", "stop" -> {}
                "refusal", "content_filter" -> throw Recusa()
                else -> throw RespostaInutil("$fim")
            }
            val dito = if (eAnthropic) escolha.getValue("content").jsonArray.map { it.jsonObject }.last { it["type"]?.jsonPrimitive?.content == "text" }.getValue("text")
            else escolha.getValue("message").jsonObject.getValue("content")
            // Modelo que não é obrigado a seguir o formato costuma pôr o JSON dentro de uma cerca de Markdown.
            val dados = json.parseToJsonElement("{${dito.jsonPrimitive.content.substringAfter('{').substringBeforeLast('}')}}").jsonObject
            if (dados.keys.none { it in esquema.getValue("properties").jsonObject }) throw RespostaInutil("nenhum dos campos pedidos")
            return dados
        } catch (e: IllegalArgumentException) {
            throw RespostaInutil("fora do formato")
        } catch (e: NoSuchElementException) {
            throw RespostaInutil("fora do formato")
        }
    }
}

internal const val SAIDA_MAXIMA = 16_000
private const val CINCO_MINUTOS = 300_000
private const val UMA_HORA = 3_600_000
/** Tokens. Cabem uma parte de texto, as instruções, o glossário, o que já se sabe e a resposta. */
private const val CONTEXTO_LOCAL = 24_576
private const val SAIDA_LOCAL = 8_000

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
