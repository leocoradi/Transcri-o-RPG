package rolou.fala

import java.text.Normalizer

private val ACENTOS = Regex("\\p{M}+")
private val SONS = listOf(
    Regex("ph") to "f", Regex("ch(?=[^aeiou]|$)") to "k", Regex("ch") to "x", Regex("sch|sh") to "x",
    Regex("qu(?=[ei])|ck|q") to "k", Regex("c(?=[eiy])") to "s", Regex("c") to "k", Regex("gu(?=[ei])") to "g",
    Regex("lh") to "li", Regex("nh") to "ni", Regex("h") to "", Regex("y") to "i", Regex("w") to "v", Regex("z") to "s",
    Regex("m(?=[^aeiou]|$)") to "n", Regex("ae|ai") to "e", Regex("l(?=[^aeiou]|$)") to "u", Regex("(.)\\1+") to "$1",
)

internal fun semAcento(s: String) = ACENTOS.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").lowercase()

/** Como a palavra soa em português, sem acento nem letra muda: "Thornhelm" e "Tornelm" ficam iguais. */
internal fun som(palavra: String) = SONS.fold(semAcento(palavra).filter { it in 'a'..'z' }) { s, (de, para) -> de.replace(s, para) }

private val PALAVRA = Regex("[\\p{L}\\p{N}]+(?:[-'][\\p{L}\\p{N}]+)*")

/**
 * Troca o que soa como um nome do glossário pelo nome escrito certo. Nome igual em som sempre entra; com uma letra de
 * diferença (duas em nomes longos) só se o transcritor já escreveu com maiúscula, para não mexer em palavra comum.
 */
fun corrigeNomes(texto: String, glossario: List<String>): String {
    val nomes = glossario.map { it.trim() }.filter { som(it).length >= 3 }.distinct()
        .map { Triple(it, som(it), PALAVRA.findAll(it).count()) }.sortedByDescending { it.second.length }
    val palavras = PALAVRA.findAll(texto).map { it.range }.toList()
    val saida = StringBuilder()
    var copiado = 0
    var i = 0
    while (i < palavras.size) {
        val abreFrase = i == 0 || texto.substring(palavras[i - 1].last + 1, palavras[i].first).any { it in ".!?" }
        val achado = nomes.asSequence().flatMap { n -> ((n.third + 1) downTo 1).asSequence().map { n to it } }
            .filter { (_, k) -> i + k <= palavras.size }
            .map { (n, k) -> Triple(n, k, texto.substring(palavras[i].first, palavras[i + k - 1].last + 1)) }
            .filter { (n, k, t) -> iguais(n.second, n.third, k, t, abreFrase) }
            .minByOrNull { (n, _, t) -> letras(n.second, som(t)) }
        if (achado == null) { i++; continue }
        val (nome, k, _) = achado
        saida.append(texto, copiado, palavras[i].first).append(nome.first)
        copiado = palavras[i + k - 1].last + 1
        i += k
    }
    return saida.append(texto, copiado, texto.length).toString()
}

private fun iguais(alvo: String, palavrasDoNome: Int, k: Int, trecho: String, abreFrase: Boolean): Boolean {
    if (trecho.any { it in ".,;:!?\n" }) return false
    val s = som(trecho)
    // Nome partido em mais palavras ("Vai Lindra") ou colado precisa soar igual.
    val folga = if (k != palavrasDoNome) 0 else if (alvo.length >= 8) 2 else if (alvo.length >= 5) 1 else 0
    val erros = letras(alvo, s)
    if (erros > folga) return false
    // Som curto se confunde com palavra comum ("Keenn" e "quem"), e no começo da frase a maiúscula não diz que é nome.
    return if (erros == 0) s.length >= 4 || trecho.first().isUpperCase() && !abreFrase else trecho.split(' ').all { it.first().isUpperCase() || it.length <= 3 } && trecho.first().isUpperCase()
}

/** Distância de edição entre dois sons. */
internal fun letras(a: String, b: String): Int {
    var antes = IntArray(b.length + 1) { it }
    for (i in a.indices) {
        val agora = IntArray(b.length + 1)
        agora[0] = i + 1
        for (j in b.indices) agora[j + 1] = minOf(antes[j + 1] + 1, agora[j] + 1, antes[j] + if (a[i] == b[j]) 0 else 1)
        antes = agora
    }
    return antes[b.length]
}
