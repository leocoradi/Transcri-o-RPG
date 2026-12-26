package rolou.fala

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.exp
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import rolou.audio.TAXA
import rolou.audio.cabecalho
import rolou.dados.json
import rolou.llm.Conta
import rolou.llm.RespostaInutil
import rolou.rede.insiste

private const val UM_MINUTO = 60_000
private const val ESPACO = ' '.code.toByte()
/** O Whisper aceita 224 tokens de contexto; os nomes que passarem daqui ainda têm a correção por som. */
private const val LETRAS_DE_NOMES = 500

/**
 * Transcreve pelo provedor escolhido, com o mesmo corte e a mesma retomada dos modelos do aparelho. Os cortes de certeza
 * foram medidos com o Whisper do aparelho e não com as APIs.
 */
internal class PorApi(private val conta: Conta, private val modelo: String, private val segue: () -> Boolean, private val espera: Long = 1000, private val nomes: () -> List<String>) : Reconhecedor {
    private val whisper = "whisper" in modelo

    // shortcut: os outros modelos não dizem quando cada frase começou, então cada envio vira uma fala só e precisa ser
    // curto para caber uma pessoa. Voltar à janela longa quando a resposta trouxer os tempos.
    override val janela get() = if (whisper) JANELA else CURTA

    override fun ouve(som: FloatArray): List<Trecho> {
        val campos = if (whisper) {
            var letras = 0
            val cabem = nomes().takeWhile { letras += it.length + 2; letras <= LETRAS_DE_NOMES }
            listOf("response_format" to "verbose_json", "language" to "pt", "prompt" to cabem.joinToString(", "))
        } else listOf("response_format" to "json", "languages[]" to "pt", "include[]" to "logprobs") + nomes().map { "keywords[]" to it }
        val limite = "rolou-${UUID.randomUUID()}"
        val corpo = formulario(limite, listOf("model" to modelo) + campos, wav(som))
        val resposta = insiste(5, espera, segue) { conta.envia("/audio/transcriptions", corpo, "multipart/form-data; boundary=$limite", UM_MINUTO) }
        return try {
            val r = json.parseToJsonElement(resposta).jsonObject
            if (whisper) r.getValue("segments").jsonArray.map { frase(it.jsonObject) } else listOfNotNull(inteira(r, som.size.toDouble() / TAXA))
        } catch (e: IllegalArgumentException) {
            throw RespostaInutil("fora do formato")
        } catch (e: NoSuchElementException) {
            throw RespostaInutil("fora do formato")
        }
    }

    private fun frase(f: JsonObject): Trecho {
        fun numero(campo: String) = f.getValue(campo).jsonPrimitive.double
        val texto = f.getValue("text").jsonPrimitive.content.trim()
        return Trecho(numero("start"), numero("end"), texto.takeIf { it.isNotEmpty() && exp(numero("avg_logprob")) >= CERTEZA_DA_FRASE })
    }

    private fun inteira(r: JsonObject, segundos: Double): Trecho? {
        val texto = r.getValue("text").jsonPrimitive.content.trim()
        if (texto.isEmpty()) return null
        // Junta em bytes: um pedaço pode terminar no meio de uma letra acentuada.
        val palavras = mutableListOf<Pair<ByteArray, Double>>()
        for (p in r["logprobs"]?.jsonArray.orEmpty().map { it.jsonObject }) {
            val bytes = (p["bytes"] as? JsonArray)?.map { it.jsonPrimitive.double.toInt().toByte() }?.toByteArray() ?: p.getValue("token").jsonPrimitive.content.toByteArray()
            val certeza = exp(p.getValue("logprob").jsonPrimitive.double)
            if (palavras.isEmpty() || bytes.firstOrNull() == ESPACO) palavras += bytes to certeza
            else palavras[palavras.lastIndex] = palavras.last().let { (antes, c) -> antes + bytes to minOf(c, certeza) }
        }
        return Trecho(0.0, segundos, if (palavras.isEmpty()) texto else comDuvida(palavras.map { (b, c) -> Palavra(b.decodeToString().trim(), c) }))
    }
}

private fun wav(som: FloatArray): ByteArray {
    val b = ByteBuffer.allocate(som.size * 2).order(ByteOrder.LITTLE_ENDIAN)
    for (x in som) b.putShort((x * 32768).toInt().coerceIn(-32768, 32767).toShort())
    return cabecalho(som.size) + b.array()
}

private fun formulario(limite: String, campos: List<Pair<String, String>>, audio: ByteArray) = ByteArrayOutputStream().apply {
    for ((nome, valor) in campos) write("--$limite\r\nContent-Disposition: form-data; name=\"$nome\"\r\n\r\n$valor\r\n".toByteArray())
    write("--$limite\r\nContent-Disposition: form-data; name=\"file\"; filename=\"trecho.wav\"\r\nContent-Type: audio/wav\r\n\r\n".toByteArray())
    write(audio)
    write("\r\n--$limite--\r\n".toByteArray())
}.toByteArray()
