package rolou.fala

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.Base64
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import rolou.audio.TAXA

private const val QUADROS = 3000
private const val SALTO = 160
private const val JANELA_FFT = 400
private const val SEGUNDOS_POR_MARCA = 0.02

/** Com ruído ou música o modelo repete o mesmo pedaço sem parar ("é, é, é, é"). Olha só o fim da lista. */
internal fun emLaco(t: List<Int>): Boolean = (1..12).any { k -> t.size >= k * 4 && t.size >= k + 14 && (1..maxOf(k * 3, 14)).all { t[t.size - it] == t[t.size - it - k] } }

/**
 * Whisper rodando direto no onnxruntime. A biblioteca de fala não devolve em Kotlin o tempo das frases nem a confiança, e
 * não aceita nomes como contexto; aqui os três vêm do mesmo laço de decodificação, com as regras de tempo do modelo original.
 */
class Whisper(pasta: File, prefixo: String, fios: Int, private val nomes: () -> List<String>) : Reconhecedor, Closeable {
    private val ort = OrtEnvironment.getEnvironment()
    // Por padrão o onnxruntime guarda a memória que já usou. Sem isso o pico cai de 2,8 para 2,1 GB, e o codificador fica de 5 a 10% mais lento.
    private val codificador = abre(File(pasta, "$prefixo-encoder.int8.onnx"), fios) { setCPUArenaAllocator(false) }
    private val decodificador = abre(File(pasta, "$prefixo-decoder.int8.onnx"), fios) { setMemoryPatternOptimization(false) }
    private val meta = codificador.metadata.customMetadata
    private fun n(chave: String) = meta.getValue(chave).toInt()

    private val fim = n("eot")
    private val inicio = n("sot")
    private val tarefa = n("transcribe")
    private val anterior = n("sot_prev")
    private val semFala = n("no_speech")
    private val marca0 = n("no_timestamps") + 1
    private val idioma = meta.getValue("all_language_tokens").split(',')[meta.getValue("all_language_codes").split(',').indexOf("pt")].toInt()
    private val contexto = n("n_text_ctx")
    private val formaMemoria = longArrayOf(n("n_text_layer").toLong(), 1, contexto.toLong(), n("n_text_state").toLong())
    private val proibidos = meta["non_speech_tokens"].orEmpty().split(',').filter { it.isNotEmpty() }.map { it.toInt() } +
        listOf(inicio, anterior, semFala, tarefa, n("translate"), marca0 - 1)
    private val filtros = filtrosMel(n("n_mels"))

    private val pedacos: Map<Int, ByteArray> = File(pasta, "$prefixo-tokens.txt").readLines().filter { it.isNotBlank() }
        .associate { it.substringAfterLast(' ').toInt() to Base64.getDecoder().decode(it.substringBeforeLast(' ', "").trimEnd('=')) }
    private val numeros = pedacos.filterValues { it.isNotEmpty() }.entries.associate { String(it.value, Charsets.ISO_8859_1) to it.key }

    private fun abre(modelo: File, fios: Int, ajusta: OrtSession.SessionOptions.() -> Unit): OrtSession =
        OrtSession.SessionOptions().use { o -> o.setIntraOpNumThreads(fios); o.ajusta(); ort.createSession(modelo.path, o) }

    override fun ouve(som: FloatArray): List<Trecho> {
        val espectro = OnnxTensor.createTensor(ort, FloatBuffer.wrap(logMel(som)), longArrayOf(1, filtros.size.toLong(), QUADROS.toLong()))
        espectro.use { mel ->
            codificador.run(mapOf(codificador.inputNames.first() to mel)).use { ouvido ->
                return frases(decodifica(ouvido[0] as OnnxTensor, ouvido[1] as OnnxTensor), min(29.98, som.size.toDouble() / TAXA))
            }
        }
    }

    private class Escolha(val token: Int, val log: Double)

    private fun decodifica(chaves: OnnxTensor, valores: OnnxTensor): List<Escolha> {
        val contextoInicial = contextoDosNomes() + listOf(inicio, idioma, tarefa)
        val saida = mutableListOf<Escolha>()
        val entradas = decodificador.inputNames.toList()
        val zeros = { OnnxTensor.createTensor(ort, FloatBuffer.allocate(formaMemoria.fold(1L, Long::times).toInt()), formaMemoria) }
        var memoria: List<OnnxTensor> = listOf(zeros(), zeros())
        var resultado: OrtSession.Result? = null
        var tokens = contextoInicial
        var posicao = 0L
        try {
            while (contextoInicial.size + saida.size < contexto - 1) {
                val t = OnnxTensor.createTensor(ort, LongBuffer.wrap(LongArray(tokens.size) { tokens[it].toLong() }), longArrayOf(1, tokens.size.toLong()))
                val p = OnnxTensor.createTensor(ort, LongBuffer.wrap(longArrayOf(posicao)), longArrayOf(1))
                val novo = t.use { p.use { decodificador.run(entradas.zip(listOf(t, memoria[0], memoria[1], chaves, valores, p)).toMap()) } }
                resultado?.close() ?: memoria.forEach { it.close() }
                resultado = novo
                memoria = listOf(novo[1] as OnnxTensor, novo[2] as OnnxTensor)
                posicao += tokens.size
                val notas = (novo[0] as OnnxTensor).floatBuffer
                val vocabulario = notas.remaining() / tokens.size
                notas.position(notas.remaining() - vocabulario)
                val e = escolhe(FloatArray(vocabulario).also { notas.get(it) }, saida)
                if (e.token == fim) break
                saida += e
                // A frase que entrou em laço sai inteira: o Transcritor ouve de novo a partir do começo dela.
                if (emLaco(saida.map { it.token })) { while (saida.last().token < marca0) saida.removeLast(); break }
                tokens = listOf(e.token)
            }
        } finally {
            resultado?.close() ?: memoria.forEach { it.close() }
        }
        return saida
    }

    /** Regras do Whisper: começa por uma marca de tempo, marcas vêm em pares e nunca andam para trás. */
    private fun escolhe(l: FloatArray, saida: List<Escolha>): Escolha {
        val nao = Float.NEGATIVE_INFINITY
        for (i in proibidos) l[i] = nao
        l.fill(nao, fim + 1, marca0)
        val ultimaEhMarca = saida.lastOrNull()?.let { it.token >= marca0 } ?: false
        val penultimaEhMarca = saida.size < 2 || saida[saida.size - 2].token >= marca0
        if (ultimaEhMarca) if (penultimaEhMarca) l.fill(nao, marca0, l.size) else l.fill(nao, 0, fim)
        saida.lastOrNull { it.token >= marca0 }?.let { l.fill(nao, marca0, it.token + if (ultimaEhMarca && !penultimaEhMarca) 0 else 1) }
        if (saida.isEmpty()) { l.fill(nao, 0, marca0); l.fill(nao, marca0 + 51, l.size) }

        val maior = l.max()
        var soma = 0.0
        var somaMarcas = 0.0
        for (i in l.indices) { val e = exp((l[i] - maior).toDouble()); soma += e; if (i >= marca0) somaMarcas += e }
        val melhorTexto = (0 until marca0).maxBy { l[it] }
        val soMarcas = somaMarcas > exp((l[melhorTexto] - maior).toDouble())
        val t = if (soMarcas) (marca0 until l.size).maxBy { l[it] } else melhorTexto
        return Escolha(t, l[t] - maior - ln(soma))
    }

    private fun frases(escolhas: List<Escolha>, duracao: Double): List<Trecho> {
        val saida = mutableListOf<Trecho>()
        var comeco = 0.0
        val aberta = mutableListOf<Escolha>()
        fun fecha(ate: Double) {
            val palavras = palavras(aberta)
            if (palavras.isNotEmpty() && ate > comeco) saida += Trecho(comeco, min(ate, duracao), comDuvida(palavras))
            aberta.clear()
        }
        for (e in escolhas) {
            if (e.token < marca0) { aberta += e; continue }
            val t = (e.token - marca0) * SEGUNDOS_POR_MARCA
            fecha(t)
            comeco = min(t, duracao)
        }
        fecha(duracao)
        return saida
    }

    private fun palavras(tokens: List<Escolha>): List<Palavra> {
        val grupos = mutableListOf<MutableList<Escolha>>()
        for (e in tokens) if (grupos.isEmpty() || pedacos.getValue(e.token).firstOrNull() == ' '.code.toByte()) grupos += mutableListOf(e) else grupos.last() += e
        return grupos.map { g -> Palavra(String(g.flatMap { pedacos.getValue(it.token).asList() }.toByteArray(), Charsets.UTF_8).trim(), exp(g.minOf { it.log })) }
            .filter { it.texto.isNotEmpty() }
    }

    /** Os nomes entram como texto anterior, em uma lista só. Um por frase, com tempo, o modelo copiava a lista no lugar da conversa. */
    private fun contextoDosNomes(): List<Int> {
        val saida = mutableListOf<Int>()
        for (nome in nomes()) {
            val t = codifica(if (saida.isEmpty()) " $nome" else ", $nome")
            // Metade do contexto é do texto da janela; o que não couber aqui ainda passa pela correção por som.
            if (saida.size + t.size <= contexto / 2 - 2) saida += t
        }
        return if (saida.isEmpty()) emptyList() else listOf(anterior) + saida + codifica(".")
    }

    private fun codifica(texto: String): List<Int> = PALAVRA.findAll(texto).flatMap { m ->
        val p = m.value.toByteArray().map { String(byteArrayOf(it), Charsets.ISO_8859_1) }.toMutableList()
        while (p.size > 1) {
            val i = (0 until p.size - 1).minBy { numeros[p[it] + p[it + 1]] ?: Int.MAX_VALUE }
            if (p[i] + p[i + 1] !in numeros) break
            p[i] += p.removeAt(i + 1)
        }
        p.map { numeros.getValue(it) }
    }.toList()

    /** Espectrograma log-mel do Whisper: 30 s, 3000 quadros, completado com silêncio. */
    private fun logMel(som: FloatArray): FloatArray {
        val quadros = min(QUADROS, som.size / SALTO + 2)
        val saida = FloatArray(filtros.size * QUADROS) { -10f }
        val x = FloatArray(JANELA_FFT)
        val potencia = FloatArray(JANELA_FFT / 2 + 1)
        // shortcut: transformada direta, ~2% do tempo de uma janela; trocar por FFT se um dia pesar
        for (q in 0 until quadros) {
            for (i in 0 until JANELA_FFT) {
                val k = q * SALTO + i - JANELA_FFT / 2
                x[i] = HANN[i] * (som.getOrElse(if (k < 0) -k else k) { 0f })
            }
            for (f in potencia.indices) {
                var re = 0f
                var im = 0f
                var a = 0
                for (i in 0 until JANELA_FFT) { re += x[i] * COS[a]; im += x[i] * SEN[a]; a += f; if (a >= JANELA_FFT) a -= JANELA_FFT }
                potencia[f] = re * re + im * im
            }
            for (m in filtros.indices) {
                val (primeiro, pesos) = filtros[m]
                var s = 0f
                for (i in pesos.indices) s += pesos[i] * potencia[primeiro + i]
                saida[m * QUADROS + q] = log10(max(s, 1e-10f))
            }
        }
        val piso = saida.max() - 8
        for (i in saida.indices) saida[i] = (max(saida[i], piso) + 4) / 4
        return saida
    }

    override fun close() {
        codificador.close()
        decodificador.close()
    }

    private companion object {
        val PALAVRA = Regex(" ?[\\p{L}\\p{N}]+| ?[^\\s\\p{L}\\p{N}]+")
        val HANN = FloatArray(JANELA_FFT) { (0.5 - 0.5 * cos(2 * PI * it / JANELA_FFT)).toFloat() }
        val COS = FloatArray(JANELA_FFT) { cos(2 * PI * it / JANELA_FFT).toFloat() }
        val SEN = FloatArray(JANELA_FFT) { sin(2 * PI * it / JANELA_FFT).toFloat() }

        /** Filtros triangulares na escala mel de Slaney: primeira frequência com peso e os pesos a partir dela. */
        fun filtrosMel(n: Int): List<Pair<Int, FloatArray>> {
            fun mel(h: Double) = if (h < 1000) h * 3 / 200 else 15 + ln(h / 1000) * 27 / ln(6.4)
            fun hertz(m: Double) = if (m < 15) m * 200 / 3 else 1000 * exp((m - 15) * ln(6.4) / 27)
            val h = DoubleArray(n + 2) { hertz(mel(TAXA / 2.0) * it / (n + 1)) }
            return List(n) { m ->
                val pesos = List(JANELA_FFT / 2 + 1) { i ->
                    val f = i * TAXA.toDouble() / JANELA_FFT
                    max(0.0, min((f - h[m]) / (h[m + 1] - h[m]), (h[m + 2] - f) / (h[m + 2] - h[m + 1]))) * 2 / (h[m + 2] - h[m])
                }
                val a = pesos.indexOfFirst { it > 0 }.coerceAtLeast(0)
                val b = pesos.indexOfLast { it > 0 }.coerceAtLeast(a)
                a to FloatArray(b - a + 1) { pesos[a + it].toFloat() }
            }
        }
    }
}
