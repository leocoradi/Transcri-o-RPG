package rolou

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import rolou.audio.Reamostra

/** Decodifica com os codecs do próprio Android: m4a, mp3, ogg, opus, flac, wav, amr. */
internal class AudioDoAndroid(private val contexto: Context, private val uri: Uri, override val nome: String) : AudioExterno {
    override fun decodifica(recebe: (ShortArray, Float) -> Unit) {
        val leitor = MediaExtractor()
        try {
            leitor.setDataSource(contexto, uri, null)
            val trilha = (0 until leitor.trackCount).firstOrNull { leitor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }
                ?: throw IOException("Nenhuma trilha de áudio")
            leitor.selectTrack(trilha)
            val formato = leitor.getTrackFormat(trilha)
            val duracao = if (formato.containsKey(MediaFormat.KEY_DURATION)) formato.getLong(MediaFormat.KEY_DURATION) else 0L
            val codec = MediaCodec.createDecoderByType(formato.getString(MediaFormat.KEY_MIME)!!)
            try {
                codec.configure(formato, null, null, 0)
                codec.start()
                corre(leitor, codec, formato, duracao, recebe)
            } finally {
                codec.release()
            }
        } catch (e: IllegalStateException) {
            // MediaCodec.CodecException é uma IllegalStateException: arquivo corrompido ou formato que o aparelho não lê.
            throw IOException(e)
        } finally {
            leitor.release()
        }
    }

    private fun corre(leitor: MediaExtractor, codec: MediaCodec, entrada: MediaFormat, duracao: Long, recebe: (ShortArray, Float) -> Unit) {
        val info = MediaCodec.BufferInfo()
        var formato = entrada
        var converte: Reamostra? = null
        var fimDaLeitura = false
        while (true) {
            if (!fimDaLeitura) {
                val i = codec.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val n = leitor.readSampleData(codec.getInputBuffer(i)!!, 0)
                    fimDaLeitura = n < 0
                    if (fimDaLeitura) codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    else codec.queueInputBuffer(i, 0, n, leitor.sampleTime, 0)
                    leitor.advance()
                }
            }
            val o = codec.dequeueOutputBuffer(info, 10_000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { formato = codec.outputFormat; converte = null }
            if (o < 0) continue
            val r = converte ?: Reamostra(formato.getInteger(MediaFormat.KEY_SAMPLE_RATE)).also { converte = it }
            if (info.size > 0) {
                val b = codec.getOutputBuffer(o)!!
                b.position(info.offset).limit(info.offset + info.size)
                val feito = if (duracao > 0) (info.presentationTimeUs.toFloat() / duracao).coerceIn(0f, 1f) else 0f
                recebe(r.entra(mono(b.order(ByteOrder.nativeOrder()), formato)), feito)
            }
            codec.releaseOutputBuffer(o, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return recebe(r.acaba(), 1f)
        }
    }

    private fun mono(b: ByteBuffer, formato: MediaFormat): FloatArray {
        val canais = formato.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val pcm = if (formato.containsKey(MediaFormat.KEY_PCM_ENCODING)) formato.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
        val le: (Int) -> Float
        val quadros: Int
        when (pcm) {
            AudioFormat.ENCODING_PCM_FLOAT -> { val f = b.asFloatBuffer(); quadros = f.remaining() / canais; le = f::get }
            AudioFormat.ENCODING_PCM_16BIT -> { val s = b.asShortBuffer(); quadros = s.remaining() / canais; le = { s.get(it) / 32768f } }
            else -> throw IOException("Formato de som não previsto: $pcm")
        }
        return FloatArray(quadros) { q -> var soma = 0f; for (c in 0 until canais) soma += le(q * canais + c); soma / canais }
    }
}
