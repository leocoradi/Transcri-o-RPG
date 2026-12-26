package rolou.resumo

import rolou.dados.Sessao
import rolou.dados.Transcricao
import rolou.duracao
import rolou.fala.INAUDIVEL
import rolou.fala.semAcento

class Momento(val em: Double, val texto: String)
class NomeCitado(val nome: String, val em: List<Double>)
class Participacao(val pessoa: Int?, val segundos: Double, val fracao: Double)

/** O resumo que sai no aparelho, só com o que dá para contar na transcrição. */
class Basico(val momentos: List<Momento>, val nomes: List<NomeCitado>, val participacao: List<Participacao>, val linhaDoTempo: List<Momento>)

private const val ANTES_DA_MARCA = 10.0
private const val SEM_FALA = 180.0

fun resumoBasico(s: Sessao, t: Transcricao, glossario: List<String>): Basico {
    // Quem marca um momento toca no botão depois que ele aconteceu: entram também os segundos anteriores.
    val momentos = s.marcas.map { m ->
        val falas = t.falas.filter { it.ini <= m && it.fim >= m - ANTES_DA_MARCA }.ifEmpty { listOfNotNull(t.falas.getOrNull(t.falaEm(m))) }
        Momento(falas.firstOrNull()?.ini ?: m, falas.joinToString("\n") { "${t.rotulo(it.pessoa)}: ${it.texto ?: INAUDIVEL}" }.ifEmpty { "Sem fala neste ponto" })
    }
    val nomes = glossario.map { nome -> NomeCitado(nome, t.falas.flatMap { f -> f.texto?.let { x -> acha(x, nome, inteira = true).map { f.ini } }.orEmpty() }) }
        .filter { it.em.isNotEmpty() }.sortedByDescending { it.em.size }
    val porPessoa = t.segundosPorPessoa()
    val total = porPessoa.values.sum()
    val participacao = porPessoa.map { (p, seg) -> Participacao(p, seg, if (total > 0) seg / total else 0.0) }.sortedByDescending { it.segundos }

    val linha = mutableListOf(Momento(0.0, "Início da gravação"))
    var calado = 0.0
    for ((ini, fim) in t.falas.map { it.ini to it.fim } + (s.segundos to s.segundos)) {
        if (ini - calado >= SEM_FALA) linha += Momento(calado, "Sem fala por ${duracao(ini - calado)}")
        calado = maxOf(calado, fim)
    }
    linha += s.marcas.map { Momento(it, "Momento marcado") }
    linha += nomes.map { Momento(it.em.first(), "${it.nome} aparece pela primeira vez") }
    return Basico(momentos, nomes, participacao, linha.sortedBy { it.em } + Momento(s.segundos, "Fim da gravação"))
}

/** Onde [busca] aparece em [texto], sem ligar para acento nem maiúscula. [inteira] ignora pedaço de palavra. */
fun acha(texto: String, busca: String, inteira: Boolean = false): List<IntRange> {
    val alvo = plano(busca.trim())
    if (alvo.isEmpty()) return emptyList()
    val onde = plano(texto)
    return generateSequence(onde.indexOf(alvo)) { onde.indexOf(alvo, it + alvo.length) }.takeWhile { it >= 0 }.map { it until it + alvo.length }
        .filter { r -> !inteira || (onde.getOrNull(r.first - 1)?.isLetterOrDigit() != true && onde.getOrNull(r.last + 1)?.isLetterOrDigit() != true) }.toList()
}

/** Letra por letra, para cada posição valer também no texto original. */
private fun plano(s: String) = String(CharArray(s.length) { i -> s[i].let { c -> if (c < '\u0080') c.lowercaseChar() else semAcento(c.toString()).firstOrNull() ?: c } })
