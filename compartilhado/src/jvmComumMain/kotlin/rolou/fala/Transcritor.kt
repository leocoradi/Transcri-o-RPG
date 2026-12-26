package rolou.fala

import kotlinx.serialization.Serializable
import rolou.audio.Som
import rolou.audio.TAXA

/** Um pedaço de texto com começo e fim em segundos. Texto null é fala que ninguém entendeu: aparece como [inaudível]. */
@Serializable
data class Trecho(val ini: Double, val fim: Double, val texto: String?)

/** Transforma até 29 s de som em trechos, com tempos contados do começo do som recebido. */
fun interface Reconhecedor {
    fun ouve(som: FloatArray): List<Trecho>
    /** Quantas amostras de cada vez, da menor à maior janela. */
    val janela: IntRange get() = JANELA
}

/** Chance de haver voz, de 0 a 1, em cada quadro de [QUADRO] amostras. */
fun interface DetectorDeVoz { fun ouve(som: FloatArray): FloatArray }

const val QUADRO = 512
internal val JANELA = 18 * TAXA..29 * TAXA
internal val CURTA = 5 * TAXA..10 * TAXA

class Janela(val trechos: List<Trecho>, val proxima: Long)

/**
 * Anda pela sessão em janelas cortadas no ponto mais silencioso, de 18 a 29 s nos modelos do aparelho. Eles escutam mais
 * contexto assim do que frase a frase, e erraram menos nos testes. Cada janela é independente: quem chama salva o
 * resultado e a próxima posição.
 */
class Transcritor(private val som: Som, private val reconhece: Reconhecedor, private val voz: DetectorDeVoz) {
    fun janela(pos: Long): Janela {
        val j = janela(pos, reconhece.janela)
        // Com voz e sem uma palavra entendida, um pedaço menor costuma salvar parte do que foi dito.
        return if (j.trechos.isNotEmpty() && j.trechos.all { it.texto == null } && j.proxima - pos > CURTA.last) janela(pos, CURTA) else j
    }

    private fun janela(pos: Long, tamanho: IntRange): Janela {
        val audio = som.leFloat(pos, tamanho.last)
        val n = if (pos + audio.size >= som.amostras) audio.size else corte(audio, tamanho.first)
        val x = audio.copyOf(n)
        val zero = pos.toDouble() / TAXA
        val falando = voz.ouve(x).map { it > 0.5f }.toBooleanArray()
        // Sem voz não há o que transcrever, e o Whisper inventa texto quando recebe só música.
        if (falando.count { it } * QUADRO < TAXA * 3 / 10) return Janela(emptyList(), pos + n)

        val lidos = semRepeticao(reconhece.ouve(x)).filter { t -> t.texto == null || vozEm(falando, t.ini, t.fim) > 0.15 }
        val ultimo = lidos.maxOfOrNull { it.fim } ?: 0.0
        val fimDaVoz = (falando.indexOfLast { it } + 1) * QUADRO.toDouble() / TAXA
        // O Whisper às vezes para no meio da janela: volta para onde ele parou.
        val volta = lidos.isNotEmpty() && fimDaVoz - ultimo > 2.5 && ultimo > 2.0 && vozEm(falando, ultimo, fimDaVoz) * (fimDaVoz - ultimo) > 1.5
        val ate = if (volta) ultimo else n.toDouble() / TAXA
        val trechos = (lidos + buracos(falando, lidos, ate)).sortedBy { it.ini }
        return Janela(trechos.map { it.copy(ini = zero + it.ini, fim = zero + it.fim) }, pos + (ate * TAXA).toLong())
    }

    /** Ponto mais baixo do volume, em média de 200 ms, de [minimo] em diante. */
    private fun corte(x: FloatArray, minimo: Int): Int {
        val passo = TAXA / 100
        val e = FloatArray(x.size / passo) { q -> var s = 0f; for (i in q * passo until (q + 1) * passo) s += x[i] * x[i]; s }
        var melhor = minimo / passo
        var menor = Float.MAX_VALUE
        for (q in minimo / passo until e.size - 10) {
            var s = 0f
            for (k in q - 10 until q + 10) s += e[k]
            if (s < menor) { menor = s; melhor = q }
        }
        return melhor * passo
    }
}

private fun vozEm(falando: BooleanArray, ini: Double, fim: Double): Double {
    val a = (ini * TAXA / QUADRO).toInt().coerceIn(0, falando.size)
    val b = (fim * TAXA / QUADRO).toInt().coerceIn(a, falando.size)
    return if (b == a) 0.0 else (a until b).count { falando[it] } / (b - a).toDouble()
}

/** Voz que durou 1,5 s ou mais e não virou texto. */
private fun buracos(falando: BooleanArray, trechos: List<Trecho>, ate: Double): List<Trecho> {
    val q = QUADRO.toDouble() / TAXA
    val livre = BooleanArray(falando.size) { i -> falando[i] && i * q < ate && trechos.none { it.ini - 0.5 <= i * q && i * q <= it.fim + 0.5 } }
    val saida = mutableListOf<Trecho>()
    var i = 0
    while (i < livre.size) {
        if (!livre[i]) { i++; continue }
        var fim = i
        var j = i
        while (j < livre.size && j - fim < 0.6 / q) { if (livre[j]) fim = j; j++ }
        if ((fim + 1 - i) * q >= 1.5) saida += Trecho(i * q, (fim + 1) * q, null)
        i = j
    }
    return saida
}

/**
 * O laço também pode sair partido em frases, ou vir do outro modelo. Oito palavras repetindo o mesmo pedaço, ou a mesma
 * frase três vezes, viram [inaudível]: não dá para saber o que foi dito ali.
 */
internal fun semRepeticao(trechos: List<Trecho>): List<Trecho> {
    fun nu(s: String?) = s.orEmpty().lowercase().filter { it.isLetterOrDigit() || it == ' ' }.split(' ').filter { it.isNotEmpty() }
    fun emLaco(p: List<String>) = (1..6).any { k ->
        var iguais = 0
        for (i in k until p.size) { iguais = if (p[i] == p[i - k]) iguais + 1 else 0; if (iguais >= maxOf(k * 3, 8 - k)) return@any true }
        false
    }
    val textos = trechos.map { nu(it.texto) }
    return trechos.mapIndexed { i, t ->
        var a = i; while (a > 0 && textos[a - 1] == textos[i]) a--
        var b = i; while (b < textos.lastIndex && textos[b + 1] == textos[i]) b++
        if (t.texto != null && (emLaco(textos[i]) || b - a >= 2)) t.copy(texto = null) else t
    }
}
