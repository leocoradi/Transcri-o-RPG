package rolou

import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.LineUnavailableException
import org.bytedeco.javacpp.Loader
import rolou.audio.FILA
import rolou.audio.Microfone
import rolou.audio.Saida
import rolou.audio.SemMicrofone
import rolou.audio.TAXA

private val FORMATO = AudioFormat(TAXA.toFloat(), 16, 1, true, false)

private fun bytes(s: ShortArray): ByteArray = ByteBuffer.allocate(s.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply { asShortBuffer().put(s) }.array()
private fun amostras(b: ByteArray, n: Int, para: ShortArray) { ByteBuffer.wrap(b, 0, n).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(para, 0, n / 2) }

internal class MicrofoneDoComputador : Microfone {
    private val linha = try {
        // Dois segundos de folga: se o sistema engasgar, o som espera na fila.
        AudioSystem.getTargetDataLine(FORMATO).apply { open(FORMATO, TAXA * 4); start() }
    } catch (e: LineUnavailableException) {
        throw SemMicrofone("ocupado")
    } catch (e: IllegalArgumentException) {
        throw SemMicrofone("nenhum microfone ligado")
    }

    override fun le(destino: ShortArray): Int {
        val b = ByteArray(destino.size * 2)
        val n = linha.read(b, 0, b.size)
        if (n <= 0) throw SemMicrofone("desligado")
        amostras(b, n, destino)
        return n / 2
    }

    override fun close() = linha.close()
}

internal class SaidaDoComputador : Saida {
    private val linha = AudioSystem.getSourceDataLine(FORMATO).apply { open(FORMATO, FILA * 2); start() }

    override fun escreve(som: ShortArray) { bytes(som).let { linha.write(it, 0, it.size) } }

    override fun close() {
        linha.flush()
        linha.close()
    }
}

/** Decodifica com o ffmpeg que vem no app: qualquer formato de áudio, e o som de vídeos. */
internal class AudioDoComputador(private val arquivo: File) : AudioExterno {
    override val nome: String = arquivo.nameWithoutExtension

    override fun decodifica(recebe: (ShortArray, Float) -> Unit) {
        val p = ProcessBuilder(
            Loader.load(org.bytedeco.ffmpeg.ffmpeg::class.java), "-hide_banner", "-nostdin", "-progress", "pipe:2", "-loglevel", "info",
            "-i", arquivo.absolutePath, "-map", "0:a:0", "-ac", "1", "-ar", "$TAXA", "-f", "s16le", "pipe:1",
        ).start()
        try {
            var total = 0.0
            // O ffmpeg conta a duração na saída de erros, que também precisa ser lida para ele não travar.
            val conversa = Thread { p.errorStream.bufferedReader().forEachLine { l -> DURACAO.find(l)?.let { m -> if (total == 0.0) total = segundos(m) } } }.apply { isDaemon = true; start() }
            var feito = 0L
            p.inputStream.buffered(1 shl 16).use { e ->
                val b = ByteArray(1 shl 16)
                while (true) {
                    val n = e.readNBytes(b, 0, b.size)
                    if (n == 0) break
                    feito += n / 2
                    recebe(ShortArray(n / 2).also { amostras(b, n / 2 * 2, it) }, if (total > 0) (feito / TAXA / total).toFloat().coerceIn(0f, 1f) else 0f)
                }
            }
            conversa.join(1000)
            if (!p.waitFor(10, TimeUnit.SECONDS) || p.exitValue() != 0) throw IOException("O ffmpeg não leu o arquivo")
        } finally {
            p.destroyForcibly()
        }
    }

    private fun segundos(m: MatchResult) = m.groupValues.drop(1).fold(0.0) { s, x -> s * 60 + x.toDouble() }

    private companion object { val DURACAO = Regex("Duration: (\\d+):(\\d+):([\\d.]+)") }
}
