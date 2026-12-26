package rolou.audio

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val ZEROS = 16

/**
 * Leva qualquer taxa para 16 kHz, com filtro que tira o que os 16 kHz não representam (senão chiado agudo vira ruído na
 * faixa da voz). Recebe o som aos pedaços e guarda o fim de um para emendar no seguinte.
 */
class Reamostra(de: Int) {
    private val divisor = generateSequence(de to TAXA) { (a, b) -> if (b == 0) null else b to a % b }.last().first
    private val fases = TAXA / divisor
    private val avanco = de / divisor
    private val corte = min(1.0, TAXA.toDouble() / de)
    private val meia = ceil(ZEROS / corte).toInt()
    private val filtros = Array(fases) { f ->
        val pesos = FloatArray(2 * meia) { i ->
            val t = i - meia + 1 - f.toDouble() / fases
            val seno = if (t == 0.0) corte else sin(PI * corte * t) / (PI * t)
            (seno * (0.5 + 0.5 * cos(PI * t / meia))).toFloat()
        }
        val soma = pesos.sum()
        FloatArray(pesos.size) { pesos[it] / soma }
    }
    private var fila = FloatArray(meia - 1)
    private var fase = 0

    fun entra(x: FloatArray): ShortArray {
        val tudo = fila + x
        val saida = ShortArray(((tudo.size - 2L * meia + 1).coerceAtLeast(0) * fases / avanco + 2).toInt())
        var n = 0
        var i = 0
        while (i + 2 * meia <= tudo.size) {
            val p = filtros[fase]
            var s = 0f
            for (k in p.indices) s += p[k] * tudo[i + k]
            saida[n++] = (s * 32767).toInt().coerceIn(-32768, 32767).toShort()
            fase += avanco
            i += fase / fases
            fase %= fases
        }
        fila = tudo.copyOfRange(min(i, tudo.size), tudo.size)
        return saida.copyOf(n)
    }

    /** O último pedaço, com silêncio no lugar do som que não veio. */
    fun acaba(): ShortArray = entra(FloatArray(meia))
}
