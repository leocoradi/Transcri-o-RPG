package rolou.fala

import java.io.ByteArrayInputStream
import javax.sound.sampled.AudioSystem
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import rolou.audio.TAXA
import rolou.llm.Conta
import rolou.llm.Pedido
import rolou.llm.Provedor
import rolou.llm.RespostaInutil
import rolou.llm.Servidor
import rolou.rede.RespostaRuim

class PorApiTest {
    private val som = FloatArray(20 * TAXA) { (sin(it * 0.05) * 0.5).toFloat() }
    private fun api(s: Servidor, p: Provedor, modelo: String, nomes: List<String> = listOf("Ormuã", "Farol de Sarn")) = PorApi(Conta(p, "segredo-de-teste", s.endereco), modelo, { true }, 1) { nomes }

    /** Os campos do formulário, e o arquivo. */
    private fun Pedido.campos(): Pair<List<Pair<String, String>>, ByteArray> {
        val limite = "--" + cabecalhos.getValue("content-type").substringAfter("boundary=")
        val bruto = String(corpo, Charsets.ISO_8859_1)
        val blocos = bruto.split(limite).drop(1).dropLast(1).map { it.removePrefix("\r\n").removeSuffix("\r\n") }
        assertTrue(bruto.endsWith("$limite--\r\n"))
        val (arquivo, campos) = blocos.partition { "filename=" in it.substringBefore("\r\n\r\n") }
        return campos.map { b -> Regex("name=\"([^\"]+)\"").find(b)!!.groupValues[1] to String(b.substringAfter("\r\n\r\n").toByteArray(Charsets.ISO_8859_1)) } to
            arquivo.single().substringAfter("\r\n\r\n").toByteArray(Charsets.ISO_8859_1)
    }

    @Test fun `Whisper da Groq traz os tempos e a duvida vira inaudivel`() = Servidor {
        200 to """{"text":"x","segments":[{"start":0.5,"end":3.0,"text":" Desce pelo poço de Ormuã.","avg_logprob":-0.2},{"start":3.0,"end":6.5,"text":" bla bla","avg_logprob":-1.4}]}"""
    }.use { s ->
        val r = api(s, Provedor.Groq, "whisper-large-v3-turbo")
        assertEquals(listOf(Trecho(0.5, 3.0, "Desce pelo poço de Ormuã."), Trecho(3.0, 6.5, null)), r.ouve(som))
        assertEquals(JANELA, r.janela)
        val foi = s.pedidos.single()
        assertEquals("/v1/audio/transcriptions", foi.caminho)
        val (campos, arquivo) = foi.campos()
        assertEquals(listOf("model" to "whisper-large-v3-turbo", "response_format" to "verbose_json", "language" to "pt", "prompt" to "Ormuã, Farol de Sarn"), campos)
        val wav = AudioSystem.getAudioInputStream(ByteArrayInputStream(arquivo))
        assertEquals(som.size.toLong(), wav.frameLength)
        assertEquals(TAXA.toFloat(), wav.format.sampleRate)
    }

    @Test fun `modelo sem tempos recebe pedacos curtos e a certeza de cada palavra`() = Servidor {
        200 to """{"text":"A ponte cede.","logprobs":[{"token":"A","logprob":-0.1},{"token":" pon","logprob":-0.1},{"token":"te","logprob":-2.5},{"token":" ced","logprob":-0.05},{"token":"e","logprob":-0.05},{"token":".","logprob":-0.01}]}"""
    }.use { s ->
        val r = api(s, Provedor.OpenAI, "gpt-transcribe")
        assertEquals(listOf(Trecho(0.0, 20.0, "A [inaudível] cede.")), r.ouve(som))
        assertEquals(CURTA, r.janela)
        val (campos, _) = s.pedidos.single().campos()
        assertEquals(listOf("model" to "gpt-transcribe", "response_format" to "json", "languages[]" to "pt", "include[]" to "logprobs", "keywords[]" to "Ormuã", "keywords[]" to "Farol de Sarn"), campos)
    }

    @Test fun `letra acentuada partida entre dois pedacos volta inteira`() = Servidor {
        200 to """{"text":"Ormuã é","logprobs":[{"token":"Ormu","bytes":[79,114,109,117],"logprob":-0.1},{"token":"\ufffd","bytes":[195],"logprob":-0.1},{"token":"\ufffd","bytes":[163],"logprob":-0.1},{"token":" é","bytes":[32,195,169],"logprob":-0.1}]}"""
    }.use { s -> assertEquals("Ormuã é", api(s, Provedor.OpenAI, "gpt-transcribe").ouve(som).single().texto) }

    @Test fun `silencio, resposta estranha, falha passageira e chave recusada`() {
        Servidor { 200 to """{"text":""}""" }.use { assertEquals(emptyList(), api(it, Provedor.OpenAI, "gpt-transcribe").ouve(som)) }
        Servidor { 200 to """{"erro":1}""" }.use { assertFailsWith<RespostaInutil> { api(it, Provedor.Groq, "whisper-large-v3").ouve(som) } }
        var vez = 0
        Servidor { if (++vez < 3) 503 to "" else 200 to """{"text":"oi"}""" }.use { assertEquals("oi", api(it, Provedor.OpenAI, "gpt-transcribe").ouve(som).single().texto) }
        Servidor { 401 to "" }.use { s -> assertFailsWith<RespostaRuim> { api(s, Provedor.OpenAI, "gpt-transcribe").ouve(som) }; assertEquals(1, s.pedidos.size) }
    }

    @Test fun `glossario grande nao estoura o contexto do Whisper`() = Servidor { 200 to """{"segments":[]}""" }.use { s ->
        api(s, Provedor.Groq, "whisper-large-v3-turbo", List(300) { "Personagem $it" }).ouve(som)
        val dito = s.pedidos.single().campos().first.last().second
        assertTrue(dito.length <= 500)
        assertContains(dito, "Personagem 0, Personagem 1")
        assertFalse(dito.endsWith(","))
    }
}
