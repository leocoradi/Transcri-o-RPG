package rolou.fala

import com.k2fsa.sherpa.onnx.FastClusteringConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSpeakerDiarization
import com.k2fsa.sherpa.onnx.OfflineSpeakerDiarizationConfig
import com.k2fsa.sherpa.onnx.OfflineSpeakerSegmentationModelConfig
import com.k2fsa.sherpa.onnx.OfflineSpeakerSegmentationPyannoteModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.Closeable
import java.io.File
import rolou.audio.TAXA

class Silero(modelo: File) : DetectorDeVoz, Closeable {
    private val vad = Vad(null, VadModelConfig(SileroVadModelConfig(model = modelo.path)))

    override fun ouve(som: FloatArray): FloatArray {
        vad.reset()
        return FloatArray(som.size / QUADRO) { vad.compute(som.copyOfRange(it * QUADRO, (it + 1) * QUADRO)) }
    }

    override fun close() = vad.release()
}

/** Parakeet v3: três vezes mais rápido que o Whisper, erra mais com eco e não recebe os nomes da campanha, que só entram depois, pelo som. */
class Parakeet(pasta: File, fios: Int) : Reconhecedor, Closeable {
    private val r = OfflineRecognizer(
        null,
        OfflineRecognizerConfig(
            modelConfig = OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    File(pasta, "encoder.int8.onnx").path, File(pasta, "decoder.int8.onnx").path, File(pasta, "joiner.int8.onnx").path,
                ),
                tokens = File(pasta, "tokens.txt").path,
                modelType = "nemo_transducer",
                numThreads = fios,
            ),
        ),
    )

    override fun ouve(som: FloatArray): List<Trecho> {
        val s = r.createStream()
        val lido = try {
            s.acceptWaveform(som, TAXA)
            r.decode(s)
            r.getResult(s)
        } finally {
            s.release()
        }
        // O modelo entrega pedaços de palavra com tempo; a frase fecha na pontuação ou em 0,8 s de pausa.
        val saida = mutableListOf<Trecho>()
        val texto = StringBuilder()
        var ini = 0.0
        for ((i, t) in lido.tokens.withIndex()) {
            val quando = lido.timestamps[i].toDouble()
            if (texto.isEmpty()) ini = quando
            texto.append(t)
            val depois = lido.timestamps.getOrNull(i + 1)?.toDouble()
            val novaPalavra = lido.tokens.getOrNull(i + 1)?.firstOrNull()?.isWhitespace() ?: true
            if (depois == null || novaPalavra && (t.trim() in listOf(".", "?", "!") || depois - quando > 0.8)) {
                val fim = quando + lido.durations.getOrElse(i) { 0f }
                if (texto.isNotBlank()) saida += Trecho(ini, maxOf(fim, ini + 0.1), texto.toString().trim())
                texto.clear()
            }
        }
        // Janela vazia faz o Transcritor ouvir de novo em pedaços curtos, onde a troca de idioma quase não acontece.
        return if (som.size > CURTA.last && saida.any { emIngles(it.texto!!) }) emptyList() else saida
    }

    override fun close() = r.release()
}

private val INGLES = "the and you is are was were that this what they have with of in it not but because who when there very think i my for".split(' ').toSet()
private val PORTUGUES = "que não e é de do da dos das em um uma para com por os as no na eu você ele ela mas se eles elas isso então muito mais como foi era tem ser".split(' ').toSet()

/** No meio de uma janela longa o Parakeet às vezes passa a escrever em inglês o que ouviu em português. */
internal fun emIngles(frase: String): Boolean {
    val palavras = frase.lowercase().split(Regex("[^a-zà-ú]+"))
    return palavras.count { it in INGLES }.let { n -> n >= 2 && n > palavras.count { it in PORTUGUES } }
}

class SeparaVozes(segmentador: File, voz: File, fios: Int) : Closeable {
    private val assinatura = SpeakerEmbeddingExtractorConfig(voz.path, fios)
    private val separa = OfflineSpeakerDiarization(
        null,
        OfflineSpeakerDiarizationConfig(
            segmentation = OfflineSpeakerSegmentationModelConfig(OfflineSpeakerSegmentationPyannoteModelConfig(segmentador.path), fios),
            embedding = assinatura,
            clustering = FastClusteringConfig(threshold = 0.6f),
            minDurationOn = 0.2f,
            minDurationOff = 0.4f,
        ),
    )
    private val assina = SpeakerEmbeddingExtractor(null, assinatura)

    /** Vozes de um bloco, com tempos a partir de [zero]. A numeração só vale depois de [juntaVozes]. */
    fun ouve(som: FloatArray, zero: Double): List<VozLocal> =
        separa.process(som).groupBy { it.speaker }.values.mapNotNull { partes ->
            val maiores = partes.sortedByDescending { it.end - it.start }
            val amostra = FloatArray(30 * TAXA)
            var n = 0
            for (p in maiores) {
                val a = (p.start * TAXA).toInt()
                val q = minOf((p.end * TAXA).toInt(), som.size) - a
                val cabe = minOf(q, amostra.size - n)
                if (cabe <= 0) break
                som.copyInto(amostra, n, a, a + cabe)
                n += cabe
            }
            val s = assina.createStream()
            try {
                s.acceptWaveform(amostra.copyOf(n), TAXA)
                s.inputFinished()
                if (!assina.isReady(s)) return@mapNotNull null
                VozLocal(assina.compute(s), partes.map { Fatia(zero + it.start, zero + it.end) })
            } finally {
                s.release()
            }
        }

    override fun close() {
        separa.release()
        assina.release()
    }
}
