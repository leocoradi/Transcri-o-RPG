package rolou.fala

const val INAUDIVEL = "[inaudível]"

/** [certeza] é a menor probabilidade que o modelo deu a um pedaço da palavra, de 0 a 1. */
internal class Palavra(val texto: String, val certeza: Double)

/** Abaixo disso a palavra sai mais errada do que certa. Medido em docs/fase-3-teste-tecnico.md. */
internal const val CERTEZA_MINIMA = 0.0

/** Troca as palavras duvidosas por [inaudível]; null se nada se salvou. */
internal fun comDuvida(palavras: List<Palavra>): String? {
    val saida = mutableListOf<String>()
    for (p in palavras) if (p.certeza >= CERTEZA_MINIMA) saida += p.texto else if (saida.lastOrNull() != INAUDIVEL) saida += INAUDIVEL
    return saida.joinToString(" ").takeIf { it != INAUDIVEL }
}
