package rolou

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.io.path.createTempDirectory
import kotlin.system.measureNanoTime
import kotlinx.serialization.json.Json
import rolou.audio.GravaBlocos
import rolou.audio.Som
import rolou.audio.TAXA
import rolou.fala.Parakeet
import rolou.fala.SeparaVozes
import rolou.fala.Silero
import rolou.fala.Transcritor
import rolou.fala.Trecho
import rolou.fala.VozLocal
import rolou.fala.Whisper
import rolou.fala.juntaVozes

/** Roda o mesmo caminho do app sobre arquivos WAV (mono, 16 kHz, 16 bits) e grava o resultado em JSON para pontuar. */
fun main(args: Array<String>) {
    val modelos = File(args[0])
    val saida = File(args[1]).apply { mkdirs() }
    val fios = System.getenv("FIOS")?.toInt() ?: 4
    val nomes = System.getenv("NOMES")?.let { File(it).readLines() }.orEmpty()
    val ate = System.getenv("ATE")?.toInt()
    val whisper = File(modelos, "sherpa-onnx-whisper-turbo")
    val parakeet = File(modelos, "sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8")
    for (f in args.drop(3).map(::File)) {
        val pasta = createTempDirectory("medir").toFile()
        val bytes = f.readBytes().let { b -> if (ate != null) b.copyOf(minOf(b.size, 44 + ate * TAXA * 2)) else b }
        val pcm = ShortArray((bytes.size - 44) / 2).also { ByteBuffer.wrap(bytes, 44, bytes.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }
        GravaBlocos(pasta).use { it.escreve(pcm) }
        val som = Som(pasta)
        val nome = f.nameWithoutExtension
        val json: String
        val ns = measureNanoTime {
            json = if (args[2] == "vozes") SeparaVozes(File(modelos, "sherpa-onnx-pyannote-segmentation-3-0/model.onnx"), File(modelos, "speaker-embedding-models/3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced.onnx"), fios).use { v ->
                val vozes = mutableListOf<VozLocal>()
                for (b in 0 until som.amostras step 300L * TAXA) vozes += v.ouve(som.leFloat(b, 300 * TAXA), b.toDouble() / TAXA)
                juntaVozes(vozes).joinToString(",", "[", "]") { "[${it.ini},${it.fim},${it.pessoa}]" }
            } else (if (args[2] == "parakeet") Parakeet(parakeet, fios) else Whisper(whisper, "turbo", fios) { nomes }).use { r ->
                val t = Silero(File(modelos, "silero_vad.onnx")).let { Transcritor(som, r, it) }
                val trechos = mutableListOf<Trecho>()
                var pos = 0L
                while (pos < som.amostras) t.janela(pos).let { trechos += it.trechos; pos = it.proxima }
                Json.encodeToString(trechos)
            }
        }
        File(saida, "$nome.${args[2]}.json").writeText(json)
        println("$nome ${args[2]} ${"%.1f".format(som.segundos / (ns / 1e9))}x o tempo real (com a carga do modelo)")
        pasta.deleteRecursively()
    }
}
