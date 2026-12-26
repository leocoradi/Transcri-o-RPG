package rolou.exporta

import rolou.dados.Transcricao
import rolou.duracao
import rolou.fala.INAUDIVEL
import rolou.hms
import rolou.porcento
import rolou.quantos
import rolou.resumo.Basico
import rolou.resumo.Narrativo
import rolou.resumo.dita

/** O que a pessoa copia ou exporta, antes de virar Markdown, TXT ou PDF. */
class Documento(val titulo: String, val detalhe: String, val partes: List<Parte>)

/** Nível 2 abre um bloco do arquivo (Transcrição, Resumo básico); nível 3 é um assunto dentro dele. */
class Parte(val titulo: String, val itens: List<Item> = emptyList(), val nivel: Int = 3)

/** Com [quem], é uma fala; sem, é um item de lista. */
class Item(val em: Double?, val texto: String, val quem: String? = null)

fun partes(t: Transcricao) = listOf(Parte("Transcrição", t.falas.map { Item(it.ini, it.texto ?: INAUDIVEL, t.rotulo(it.pessoa)) }, 2))

fun partes(r: Basico, t: Transcricao) = listOf(
    Parte("Resumo básico", nivel = 2),
    Parte("Momentos marcados", r.momentos.map { Item(it.em, it.texto) }),
    Parte("Nomes do glossário", r.nomes.map { n -> Item(n.em.first(), "${n.nome}, ${quantos(n.em.size, "vez", "vezes")}: ${n.em.distinct().joinToString { hms(it) }}") }),
    Parte("Tempo de fala", r.participacao.map { Item(null, "${t.rotulo(it.pessoa)}: ${duracao(it.segundos)}, ${porcento(it.fracao)}") }),
    Parte("Linha do tempo", r.linhaDoTempo.map { Item(it.em, it.texto) }),
).filter { it.nivel == 2 || it.itens.isNotEmpty() }

fun partes(n: Narrativo, t: Transcricao) = listOf(Parte("Resumo narrativo", nivel = 2)) +
    n.filterValues { it.isNotEmpty() }.map { (a, notas) -> Parte(a.titulo, notas.map { Item(t.falas[it.fala].ini, it.dita(t)) }) }

fun Documento.txt() = buildString {
    append(titulo).append('\n').append(detalhe).append('\n')
    for (p in partes) {
        append('\n').append(if (p.nivel == 2) p.titulo.uppercase() else p.titulo).append("\n\n")
        for (i in p.itens) {
            if (i.quem == null) append("- ")
            i.em?.let { append("[${hms(it)}] ") }
            i.quem?.let { append("$it: ") }
            append(i.texto.replace("\n", "\n  ")).append('\n')
        }
    }
}

fun Documento.markdown() = buildString {
    append("# ").append(literal(titulo)).append("\n\n").append(literal(detalhe)).append('\n')
    for (p in partes) {
        append('\n').append("#".repeat(p.nivel)).append(' ').append(literal(p.titulo)).append("\n\n")
        for (i in p.itens) {
            if (i.quem == null) append("- ")
            val antes = listOfNotNull(i.em?.let(::hms), i.quem?.let { literal(it) + ":" }).joinToString(" ")
            if (antes.isNotEmpty()) append("**").append(antes).append("** ")
            append(literal(i.texto).replace("\n", "  \n  ")).append(if (i.quem == null) "\n" else "\n\n")
        }
    }
}.trimEnd() + "\n"

/** Sinal que o Markdown leria como formatação volta a ser só um sinal. */
private fun literal(s: String) = FORMATA.replace(s, """\\$0""")
private val FORMATA = Regex("""(?m)[\\*_`<]|^[#>]|^[-+](?= )|(?<=^\d{1,9})[.)](?= )""")
