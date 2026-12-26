package rolou.fala

import kotlin.math.sqrt
import kotlinx.serialization.Serializable

@Serializable data class Fatia(val ini: Double, val fim: Double)

/** Uma voz dentro de um bloco de cinco minutos. */
@Serializable
class VozLocal(val assinatura: FloatArray, val fatias: List<Fatia>) {
    val segundos get() = fatias.sumOf { it.fim - it.ini }
}

data class Turno(val ini: Double, val fim: Double, val pessoa: Int)

private const val FALA_LONGA = 10.0
private const val MESMA_VOZ = 0.35
private const val VOZ_PARECIDA = 0.55

/**
 * Casa as vozes de todos os blocos e numera por ordem de chegada, então a Pessoa 1 é a mesma do início ao fim.
 * Quem falou 10 s ou mais num bloco forma os grupos; fala curta tem assinatura fraca e só entra no grupo mais parecido.
 */
fun juntaVozes(vozes: List<VozLocal>): List<Turno> {
    if (vozes.isEmpty()) return emptyList()
    val base = vozes.map { unitario(it.assinatura) }
    val ancoras = vozes.indices.filter { vozes[it].segundos >= FALA_LONGA }.ifEmpty { vozes.indices.toList() }
    val membros = ancoras.map { mutableListOf(it) }.toMutableList()
    val centros = ancoras.map { i -> FloatArray(base[i].size) { k -> base[i][k] * minOf(vozes[i].segundos, 60.0).toFloat() } }.toMutableList()
    // shortcut: compara todos os pares a cada junção; com 8 vozes por bloco aguenta 10 h, depois disso guardar as distâncias
    while (membros.size > 1) {
        val c = centros.map(::unitario)
        var melhor = MESMA_VOZ
        var par: Pair<Int, Int>? = null
        for (i in c.indices) for (j in i + 1 until c.size) { val d = distancia(c[i], c[j]); if (d < melhor) { melhor = d; par = i to j } }
        val (i, j) = par ?: break
        membros[i] += membros.removeAt(j)
        val outro = centros.removeAt(j)
        for (k in outro.indices) centros[i][k] += outro[k]
    }
    val c = centros.map(::unitario).toMutableList()
    for (i in vozes.indices - ancoras.toSet()) {
        val k = c.indices.minBy { distancia(c[it], base[i]) }
        if (distancia(c[k], base[i]) < VOZ_PARECIDA) membros[k] += i else { membros += mutableListOf(i); c += base[i] }
    }
    return membros.map { m -> m.flatMap { vozes[it].fatias }.sortedBy { it.ini } }.sortedBy { it.first().ini }
        .flatMapIndexed { n, fatias -> fatias.map { Turno(it.ini, it.fim, n + 1) } }.sortedBy { it.ini }
}

private fun unitario(v: FloatArray): FloatArray { val n = sqrt(v.sumOf { (it * it).toDouble() }).toFloat().coerceAtLeast(1e-9f); return FloatArray(v.size) { v[it] / n } }
private fun distancia(a: FloatArray, b: FloatArray): Double { var s = 0.0; for (i in a.indices) s += a[i] * b[i]; return 1 - s }

/** Quem mais falou durante o trecho; se ninguém foi detectado ali, quem estava mais perto (até 2 s). */
fun quemFalou(ini: Double, fim: Double, turnos: List<Turno>): Int? {
    val tempo = turnos.groupBy { it.pessoa }.mapValues { (_, t) -> t.sumOf { (minOf(it.fim, fim) - maxOf(it.ini, ini)).coerceAtLeast(0.0) } }
    tempo.maxByOrNull { it.value }?.let { if (it.value > 0) return it.key }
    return turnos.map { it.pessoa to maxOf(it.ini - fim, ini - it.fim) }.minByOrNull { it.second }?.takeIf { it.second < 2 }?.first
}
