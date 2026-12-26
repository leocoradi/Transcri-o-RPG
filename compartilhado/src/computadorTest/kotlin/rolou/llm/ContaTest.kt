package rolou.llm

import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import rolou.rede.RespostaRuim
import rolou.rede.insiste

class ContaTest {
    private val esquema = objeto("oi" to TEXTO)
    private fun Servidor.conta(p: Provedor) = Conta(p, "segredo-de-teste", endereco)
    private fun Conta.pergunta() = pergunta("modelo-x", "instrução", "texto", esquema)

    @Test fun `formato da OpenAI, que Google e Groq tambem usam`() = Servidor { 200 to comoOpenAI("""{"oi":"tudo bem"}""") }.use { s ->
        for (p in listOf(Provedor.OpenAI, Provedor.Google, Provedor.Groq)) {
            assertEquals("tudo bem", s.conta(p).pergunta().getValue("oi").jsonPrimitive.content)
            val foi = s.pedidos.last()
            assertEquals("/v1/chat/completions", foi.caminho)
            assertEquals("Bearer segredo-de-teste", foi.cabecalhos["authorization"])
            assertEquals(listOf("system", "user"), foi.dados.getValue("messages").jsonArray.map { it.jsonObject.getValue("role").jsonPrimitive.content })
            val formato = foi.dados.getValue("response_format").jsonObject
            assertEquals("json_schema", formato.getValue("type").jsonPrimitive.content)
            assertEquals(esquema, formato.getValue("json_schema").jsonObject.getValue("schema"))
            assertEquals(if (p == Provedor.OpenAI) "false" else null, foi.dados["store"]?.jsonPrimitive?.content, "só a OpenAI recebe store")
        }
    }

    @Test fun `formato da Anthropic`() = Servidor { 200 to comoAnthropic("""{"oi":"tudo bem"}""") }.use { s ->
        assertEquals("tudo bem", s.conta(Provedor.Anthropic).pergunta().getValue("oi").jsonPrimitive.content)
        val foi = s.pedidos.single()
        assertEquals("/v1/messages", foi.caminho)
        assertEquals("segredo-de-teste", foi.cabecalhos["x-api-key"])
        assertEquals("2026-10-21", foi.cabecalhos["anthropic-version"])
        assertNull(foi.cabecalhos["authorization"])
        assertEquals("instrução", foi.dados.getValue("system").jsonPrimitive.content)
        assertEquals(esquema, foi.dados.getValue("output_config").jsonObject.getValue("format").jsonObject.getValue("schema"))
        assertFalse(foi.dados.keys.any { it in listOf("temperature", "top_p", "top_k", "response_format", "store") })
    }

    @Test fun `formato da NVIDIA, com a chave conferida em um pedido de verdade`() = Servidor { p ->
        // A lista de modelos responde até para quem não tem chave.
        if (p.caminho.endsWith("/models") || p.cabecalhos["authorization"] == "Bearer segredo-de-teste") 200 to comoOpenAI("```json\n{\"oi\":\"tudo bem\"}\n```") else 401 to ""
    }.use { s ->
        assertEquals("tudo bem", s.conta(Provedor.NVIDIA).pergunta().getValue("oi").jsonPrimitive.content)
        val foi = s.pedidos.single().dados
        assertEquals("16000", foi.getValue("max_tokens").jsonPrimitive.content)
        assertNull(foi["max_completion_tokens"])
        assertEquals("none", foi.getValue("reasoning_effort").jsonPrimitive.content)
        assertContains(foi.getValue("messages").jsonArray.first().jsonObject.getValue("content").jsonPrimitive.content, "$esquema")
        assertEquals(401, assertFailsWith<RespostaRuim> { Conta(Provedor.NVIDIA, "chave-errada", s.endereco).confere() }.codigo)
        s.conta(Provedor.NVIDIA).confere()
    }

    private val tags = arrayOf("""{"name":"qwen4:latest","size":37000000000}""", """{"name":"disfarce:latest","remote_model":"qwen4","remote_host":"https://ollama.com:11434"}""", """{"name":"copia:cloud"}""")

    @Test fun `modelo do computador, sem chave e com o contexto no pedido`() = Servidor(atende = ollama(*tags) { """{"oi":"tudo bem"}""" }).use { s ->
        for (nome in listOf("qwen4", "Qwen4:latest")) assertEquals("tudo bem", s.conta(Provedor.Local).pergunta(nome, "instrução", "texto", esquema).getValue("oi").jsonPrimitive.content)
        val foi = s.pedidos.last()
        assertEquals("/v1/api/chat", foi.caminho)
        assertTrue(s.pedidos.none { "authorization" in it.cabecalhos || "segredo" in it.texto })
        assertEquals(esquema, foi.dados["format"])
        for (nao in listOf("stream", "think", "truncate")) assertEquals("false", foi.dados.getValue(nao).jsonPrimitive.content, nao)
        assertEquals("24576", foi.dados.getValue("options").jsonObject.getValue("num_ctx").jsonPrimitive.content)
        assertContains(foi.dados.getValue("messages").jsonArray.first().jsonObject.getValue("content").jsonPrimitive.content, "$esquema")
    }

    @Test fun `texto so vai para modelo que esta mesmo no computador`() = Servidor(atende = ollama(*tags) { "{}" }).use { s ->
        // Sem esta conferência, o Ollama repassa o pedido aos servidores dele.
        for (nome in listOf("qwen4:cloud", "qwen4:35b-a3b-CLOUD", "copia:cloud", "disfarce", "disfarce:latest", "qwen3.5")) {
            val e = assertFailsWith<RespostaRuim>(nome) { s.conta(Provedor.Local).pergunta(nome, "instrução", "texto", esquema) }
            assertContains(motivo(e, Provedor.Local, nome), if (nome.endsWith("cloud", true)) "fora deste computador" else "ollama pull $nome")
        }
        assertTrue(s.pedidos.all { it.caminho == "/v1/api/tags" }, "o texto saiu: ${s.pedidos.map { it.caminho }}")
    }

    @Test fun `resposta cortada, recusada ou fora do formato nao passa por boa`() {
        Servidor { 200 to comoOpenAI("""{"oi":"tu""", "length") }.use { assertFailsWith<RespostaInutil> { it.conta(Provedor.OpenAI).pergunta() } }
        Servidor { 200 to comoOpenAI("", "content_filter") }.use { assertFailsWith<Recusa> { it.conta(Provedor.OpenAI).pergunta() } }
        Servidor { 200 to comoOpenAI("""{"ola":"x"}""") }.use { assertFailsWith<RespostaInutil>("nada do que foi pedido") { it.conta(Provedor.NVIDIA).pergunta() } }
        Servidor { 200 to comoOpenAI("Claro! Aqui vai o resumo") }.use { assertFailsWith<RespostaInutil> { it.conta(Provedor.Groq).pergunta() } }
        Servidor { 200 to """{"choices":[]}""" }.use { assertFailsWith<RespostaInutil> { it.conta(Provedor.Google).pergunta() } }
        Servidor { 200 to "<html>" }.use { assertFailsWith<RespostaInutil> { it.conta(Provedor.OpenAI).pergunta() } }
        Servidor { 200 to """{"choices":[{"finish_reason":"stop","message":{"content":null,"refusal":"não posso"}}]}""" }.use { assertFailsWith<RespostaInutil> { it.conta(Provedor.OpenAI).pergunta() } }
        for (fim in listOf("max_tokens", "schema_enforcement_failed", "model_context_window_exceeded")) {
            Servidor { 200 to comoAnthropic("""{"oi":"x"}""", fim) }.use { assertFailsWith<RespostaInutil>(fim) { it.conta(Provedor.Anthropic).pergunta() } }
        }
        Servidor { 200 to comoAnthropic("", "refusal") }.use { assertFailsWith<Recusa> { it.conta(Provedor.Anthropic).pergunta() } }
    }

    @Test fun `erro do provedor nao leva o corpo da resposta nem a chave`() = Servidor { 401 to "Incorrect API key provided: segredo-de-teste" }.use { s ->
        val e = assertFailsWith<RespostaRuim> { s.conta(Provedor.OpenAI).confere() }
        assertEquals(401, e.codigo)
        assertFalse("segredo" in e.stackTraceToString())
        assertEquals("/v1/models", s.pedidos.single().caminho)
    }

    @Test fun `desvio para outro servidor nao e seguido`() = Servidor { 302 to "" }.use { s ->
        assertEquals(302, assertFailsWith<RespostaRuim> { s.conta(Provedor.OpenAI).confere() }.codigo)
        assertEquals(1, s.pedidos.size)
    }

    @Test fun `espera o tempo que o provedor pede e desiste se for demais`() {
        var vez = 0
        Servidor(espere = "0.3") { if (++vez < 3) 429 to "" else 200 to comoOpenAI("""{"oi":"x"}""") }.use { s ->
            val ini = System.nanoTime()
            insiste(5, 1) { s.conta(Provedor.OpenAI).pergunta() }
            assertEquals(3, s.pedidos.size)
            assert((System.nanoTime() - ini) / 1e9 >= 0.6)
        }
        Servidor(espere = "3600") { 429 to "" }.use { s ->
            assertEquals(429, assertFailsWith<RespostaRuim> { insiste(5, 1) { s.conta(Provedor.OpenAI).pergunta() } }.codigo)
            assertEquals(1, s.pedidos.size, "não adianta insistir quando o provedor pede uma hora")
        }
        Servidor { 401 to "" }.use { s ->
            assertFailsWith<RespostaRuim> { insiste(5, 1) { s.conta(Provedor.OpenAI).pergunta() } }
            assertEquals(1, s.pedidos.size, "chave errada não muda com insistência")
        }
    }

    @Test fun `servidor fechado e queda de rede`() {
        val porta = ServerSocket(0).use { it.localPort }
        assertFailsWith<java.io.IOException> { Conta(Provedor.OpenAI, "segredo-de-teste", "http://127.0.0.1:$porta/v1").pergunta() }
        val e = assertFailsWith<java.io.IOException> { Conta(Provedor.Local, "", "http://127.0.0.1:$porta").pergunta() }
        assertContains(motivo(e, Provedor.Local, "qwen4"), "O Ollama não está aberto")
    }
}
