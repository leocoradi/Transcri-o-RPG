package rolou.fala

import kotlin.math.exp
import kotlin.math.ln

const val INAUDIVEL = "[inaudível]"

/** [certeza] é a menor probabilidade que o modelo deu a um pedaço da palavra, de 0 a 1. */
internal class Palavra(val texto: String, val certeza: Double)

// Medidos em docs/fase-3-teste-tecnico.md. Uma palavra trocada numa frase boa se entende pelo resto; frase inteira
// duvidosa costuma dizer outra coisa.
private const val CERTEZA_DA_PALAVRA = 0.2
internal const val CERTEZA_DA_FRASE = 0.4

/** Troca o que é duvidoso por [inaudível]; null se a frase toda é duvidosa. */
internal fun comDuvida(palavras: List<Palavra>): String? {
    if (exp(palavras.sumOf { ln(it.certeza.coerceAtLeast(1e-6)) } / palavras.size) < CERTEZA_DA_FRASE) return null
    val saida = mutableListOf<String>()
    for (p in palavras) if (p.certeza >= CERTEZA_DA_PALAVRA) saida += p.texto else if (saida.lastOrNull() != INAUDIVEL) saida += INAUDIVEL
    return saida.joinToString(" ")
}
