package rolou.audio

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10

/** Tudo no app é mono de 16 kHz em 16 bits: é o que os modelos de fala leem. */
const val TAXA = 16_000
const val BYTES_POR_SEGUNDO = TAXA * 2L
const val SEGUNDOS_POR_BLOCO = 60
private const val CABECALHO = 44

// shortcut: WAV ocupa 115 MB por hora, comprimir em AAC quando o espaço incomodar
/** Grava a sessão em arquivos de um minuto. Se o app morrer, o que já foi escrito continua legível. */
class GravaBlocos(private val pasta: File) : Closeable {
    private var arquivo: RandomAccessFile? = null
    private var noBloco = 0
    var prontos = 0
        private set

    init {
        check(pasta.isDirectory || pasta.mkdirs()) { "Não consegui criar a pasta da gravação" }
        prontos = arquivos(pasta).lastOrNull()?.nameWithoutExtension?.toInt() ?: 0
    }

    fun escreve(som: ShortArray, n: Int = som.size) {
        var i = 0
        while (i < n) {
            val f = arquivo ?: RandomAccessFile(File(pasta, "%05d.wav".format(prontos + 1)), "rw").also {
                it.write(cabecalho(0))
                arquivo = it
                noBloco = 0
            }
            val q = minOf(n - i, SEGUNDOS_POR_BLOCO * TAXA - noBloco)
            val b = ByteBuffer.allocate(q * 2).order(ByteOrder.LITTLE_ENDIAN)
            b.asShortBuffer().put(som, i, q)
            f.write(b.array())
            noBloco += q
            i += q
            if (noBloco == SEGUNDOS_POR_BLOCO * TAXA) fechaBloco()
        }
    }

    /** Fecha o bloco atual e só volta depois que o sistema confirma que ele está no disco. */
    fun fechaBloco() {
        val f = arquivo ?: return
        arquivo = null
        prontos++
        f.use {
            it.seek(0)
            it.write(cabecalho(noBloco))
            it.fd.sync()
        }
    }

    override fun close() = fechaBloco()
}

private fun arquivos(pasta: File) = pasta.listFiles { f -> f.extension == "wav" }.orEmpty().sortedBy { it.name }

internal fun cabecalho(amostras: Int): ByteArray {
    val dados = amostras * 2
    return ByteBuffer.allocate(CABECALHO).order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".toByteArray()).putInt(36 + dados).put("WAVEfmt ".toByteArray()).putInt(16)
        .putShort(1).putShort(1).putInt(TAXA).putInt(TAXA * 2).putShort(2).putShort(16)
        .put("data".toByteArray()).putInt(dados).array()
}

/** Altura da barra, de 0 a 1, para um pico de 0 a 1. O ouvido percebe volume em escala logarítmica: -50 dB é o chão. */
fun altura(pico: Float): Float = ((20 * log10(pico) + 50) / 50).coerceIn(0f, 1f)

/** A sessão inteira vista como um som só, lida aos pedaços: quatro horas não cabem na memória de um celular. */
class Som(pasta: File) {
    // O tamanho vem do arquivo e não do cabeçalho, que fica zerado se o app morrer no meio do bloco.
    private val blocos = arquivos(pasta).map { it to ((it.length() - CABECALHO).coerceAtLeast(0) / 2) }.filter { it.second > 0 }
    private val inicios = blocos.runningFold(0L) { soma, b -> soma + b.second }
    val amostras get() = inicios.last()
    val segundos get() = amostras.toDouble() / TAXA

    fun le(inicio: Long, quantas: Int): ShortArray {
        val fim = minOf(amostras, inicio + quantas)
        val saida = ShortArray((fim - inicio).coerceAtLeast(0).toInt())
        var pos = inicio
        while (pos < fim) {
            val k = inicios.indexOfLast { it <= pos }.coerceAtMost(blocos.lastIndex)
            val (arquivo, tamanho) = blocos[k]
            val dentro = pos - inicios[k]
            val n = minOf(tamanho - dentro, fim - pos).toInt()
            val bytes = ByteArray(n * 2)
            RandomAccessFile(arquivo, "r").use { it.seek(CABECALHO + dentro * 2); it.readFully(bytes) }
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(saida, (pos - inicio).toInt(), n)
            pos += n
        }
        return saida
    }

    /** Volume em [n] pontos, para desenhar a onda. Lê só 100 ms de cada ponto, para uma sessão de horas abrir na hora. */
    fun onda(n: Int, de: Double = 0.0, ate: Double = segundos): List<Float> = List(n) { i ->
        altura(le(((de + (ate - de) * (i + 0.5) / n) * TAXA).toLong(), TAXA / 10).maxOfOrNull { abs(it.toInt()) }?.div(32768f) ?: 0f)
    }

    fun leFloat(inicio: Long, quantas: Int) = le(inicio, quantas).let { s -> FloatArray(s.size) { s[it] / 32768f } }
}
