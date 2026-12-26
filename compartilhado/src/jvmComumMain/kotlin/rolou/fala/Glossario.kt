package rolou.fala

import java.text.Normalizer

private val ACENTOS = Regex("\\p{M}+")
private val SONS = listOf(
    Regex("ph") to "f", Regex("ch(?=[^aeiou]|$)") to "k", Regex("ch") to "x", Regex("sch|sh") to "x",
    Regex("qu(?=[ei])|ck|q") to "k", Regex("c(?=[eiy])") to "s", Regex("c") to "k", Regex("gu(?=[ei])") to "g",
    Regex("lh") to "li", Regex("nh") to "ni", Regex("h") to "", Regex("y") to "i", Regex("w") to "v", Regex("z") to "s",
    Regex("m(?=[^aeiou]|$)") to "n", Regex("ae|ai(?!ni)") to "e", Regex("l(?=[^aeiou]|$)") to "u", Regex("(.)\\1+") to "$1",
)

internal fun semAcento(s: String) = ACENTOS.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").lowercase()

/** Como a palavra soa em português, sem acento nem letra muda: "Thornhelm" e "Tornelm" ficam iguais. */
internal fun som(palavra: String) = SONS.fold(semAcento(palavra).filter { it in 'a'..'z' }) { s, (de, para) -> de.replace(s, para) }

private val PALAVRA = Regex("[\\p{L}\\p{N}]+(?:[-'][\\p{L}\\p{N}]+)*")

private fun palavras(texto: String) = PALAVRA.findAll(texto).map { it.range }.toList()
private fun abreFrase(texto: String, palavras: List<IntRange>, i: Int) = i == 0 || texto.substring(palavras[i - 1].last + 1, palavras[i].first).any { it in ".!?" }

/** As palavras que a sessão escreve mais vezes com minúscula. São comuns mesmo quando a maiúscula de começo de frase as faz parecer nome. */
internal fun comuns(textos: List<String>): Set<String> {
    val saldo = HashMap<String, Int>()
    for (t in textos) palavras(t).let { ps ->
        for ((i, p) in ps.withIndex()) {
            val minuscula = t[p.first].isLowerCase()
            if (minuscula || !abreFrase(t, ps, i)) saldo.merge(t.substring(p).lowercase(), if (minuscula) 1 else -1, Int::plus)
        }
    }
    return saldo.filterValues { it > 0 }.keys
}

/**
 * Troca o que soa como um nome do glossário pelo nome escrito certo. Com letras diferentes das do nome, só muda o que o
 * transcritor escreveu com maiúscula e não está em [comuns]: uma personagem Sera não pode trocar todo "será" da sessão.
 */
fun corrigeNomes(texto: String, glossario: List<String>, comuns: Set<String>): String {
    val nomes = glossario.map { it.trim() }.filter { som(it).length >= 3 }.distinct().map(::Nome).sortedByDescending { it.som.length }
    val palavras = palavras(texto)
    fun trecho(de: Int, k: Int) = texto.substring(palavras[de].first, palavras[de + k - 1].last + 1)
    // Cada trecho é comparado com todos os nomes: sem guardar o som, uma sessão de 4 horas levava 6 s aqui.
    val sons = HashMap<String, String>()
    fun Nome.erros(t: String) = letras(som, sons.getOrPut(t) { som(t) })
    val saida = StringBuilder()
    var copiado = 0
    var i = 0
    while (i < palavras.size) {
        val abre = abreFrase(texto, palavras, i)
        val achado = nomes.asSequence().flatMap { n -> (1..n.partes + 1).asSequence().map { n to it } }
            .filter { (_, k) -> i + k <= palavras.size }
            .map { (n, k) -> Triple(n, k, trecho(i, k)) }
            .filter { (n, k, t) -> n.escritoEm(t, k, n.erros(t), abre, comuns) }
            // "o Oryndel" soa como "Oryndel": a palavra da frente só faz parte do nome se ele piorar sem ela.
            .filter { (n, k, t) -> k == 1 || n.erros(trecho(i + 1, k - 1)) > n.erros(t) }
            .minByOrNull { (n, _, t) -> n.erros(t) }
        if (achado == null) { i++; continue }
        val (nome, k, _) = achado
        saida.append(texto, copiado, palavras[i].first).append(nome.escrito)
        copiado = palavras[i + k - 1].last + 1
        i += k
    }
    return saida.append(texto, copiado, texto.length).toString()
}

private class Nome(val escrito: String) {
    val som = som(escrito)
    private val inteiras = palavras(escrito).size
    /** "Pé-de-Vento" é uma palavra em três partes, e o transcritor costuma escrever as três soltas. */
    val partes = escrito.split(' ', '-').size
    private val colado = junto(escrito)

    private fun junto(t: String) = t.lowercase().filter { it != ' ' && it != '-' }

    /** Se as [k] palavras de [t], com [erros] letras de diferença no som, são este nome escrito certo ou como soou. */
    fun escritoEm(t: String, k: Int, erros: Int, abreFrase: Boolean, comuns: Set<String>): Boolean {
        if (t.any { it in ".,;:!?\n" }) return false
        if (k == partes && junto(t) == colado) return true
        // Nome partido em mais palavras ("Vai Lindra") ou colado precisa soar igual.
        val folga = if (k != inteiras) 0 else if (som.length >= 8) 2 else if (som.length >= 5) 1 else 0
        if (erros > folga) return false
        return when {
            partes > 1 -> erros == 0 || t.first().isUpperCase() && t.split(' ').all { it.length <= 3 || it.first().isUpperCase() }
            // "um Brafel" é Umbrafel; "a mira" não é Amira.
            k > 1 -> t.drop(1).any(Char::isUpperCase)
            // Som curto se confunde com palavra comum ("Keenn" e "quem"), e no começo da frase a maiúscula não diz que é nome.
            else -> t.first().isUpperCase() && t.lowercase() !in comuns && (erros > 0 || som.length >= 4 || !abreFrase)
        }
    }
}

/** Se [ouvido] começa com o som de [palavra], com menos da metade das letras diferente. */
internal fun soaComo(palavra: String, ouvido: String): Boolean {
    val p = som(palavra)
    val o = som(ouvido)
    return (0..o.length).minOf { letras(p, o.take(it)) } <= (p.length - 1) / 2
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
