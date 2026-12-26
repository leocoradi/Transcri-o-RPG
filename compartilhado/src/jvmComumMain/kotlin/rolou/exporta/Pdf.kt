package rolou.exporta

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.Locale
import java.util.TreeMap
import java.util.zip.DeflaterOutputStream
import rolou.hms

// Folha A4, em pontos (1/72 de polegada).
private const val LARGURA = 595.0
private const val ALTURA = 842.0
private const val MARGEM = 56.0

/**
 * PDF com texto de verdade, que dá para buscar e copiar. O Android tem gerador próprio e o Java do computador não tem
 * nenhum; este serve aos dois, e um teste só cobre os dois.
 * shortcut: uma fonte só, com letras latinas; se alguém jogar em outro alfabeto, embutir uma segunda fonte.
 */
fun Documento.pdf(fonte: ByteArray): ByteArray {
    val f = Fonte(fonte)
    val paginas = mutableListOf(StringBuilder())
    var y = ALTURA - MARGEM

    fun escreve(texto: String, tamanho: Double, forte: Int = 0, recuo: Double = 0.0, antes: Double = 0.0) {
        val altura = tamanho * 1.45
        y -= antes
        for (r in quebra(texto, (LARGURA - 2 * MARGEM - recuo) / tamanho * 1000, f)) {
            if (y - altura < MARGEM) { paginas += StringBuilder(); y = ALTURA - MARGEM }
            y -= altura
            // Não há negrito na fonte: a parte forte sai com um contorno fino por cima.
            val meio = forte.coerceIn(r.first, r.last + 1)
            paginas.last().append("BT /F %.1f Tf %.2f %.2f Td 2 Tr %.2f w %s Tj 0 Tr %s Tj ET\n".format(Locale.ROOT, tamanho, MARGEM + recuo, y, tamanho * 0.035, f.usa(texto.substring(r.first, meio)), f.usa(texto.substring(meio, r.last + 1))))
        }
    }

    escreve(titulo, 20.0, titulo.length)
    escreve(detalhe, 11.0)
    for (p in partes) {
        // Um título não fica sozinho no pé da página.
        if (y < MARGEM + 90) { paginas += StringBuilder(); y = ALTURA - MARGEM }
        if (p.nivel == 2) escreve(p.titulo, 15.0, p.titulo.length, antes = 18.0) else escreve(p.titulo, 12.0, p.titulo.length, antes = 10.0)
        for (i in p.itens) {
            val inicio = listOfNotNull(i.em?.let(::hms), i.quem).joinToString("  ")
            val linhas = i.texto.split('\n')
            escreve(if (inicio.isEmpty()) linhas[0] else "$inicio  ${linhas[0]}", 11.0, inicio.length, antes = 5.0)
            for (l in linhas.drop(1)) escreve(l, 11.0, recuo = 14.0)
        }
    }
    return arquivo(paginas.map { it.toString().toByteArray(Charsets.ISO_8859_1) }, f, titulo)
}

/** Quebra em linhas que cabem em [cabe] milésimos do tamanho da letra. Palavra maior que a linha é cortada. */
private fun quebra(texto: String, cabe: Double, f: Fonte): List<IntRange> {
    val linhas = mutableListOf<IntRange>()
    var ini = 0
    var espaco = -1
    var soma = 0
    var i = 0
    while (i < texto.length) {
        soma += f.largura(texto[i])
        if (texto[i] == ' ') espaco = i
        else if (soma > cabe && i > ini) {
            val fim = if (espaco > ini) espaco else i
            linhas += ini until fim
            ini = if (espaco > ini) espaco + 1 else i
            i = ini
            espaco = -1
            soma = 0
            continue
        }
        i++
    }
    return linhas + listOf(ini until texto.length)
}

/** Lê do TrueType só o que o PDF pede: em que desenho está cada letra e a largura dele. */
private class Fonte(val bytes: ByteArray) {
    private val b = ByteBuffer.wrap(bytes)
    private fun u16(p: Int) = b.getShort(p).toInt() and 0xFFFF
    private val tabelas = (0 until u16(4)).associate { val p = 12 + 16 * it; String(bytes, p, 4, Charsets.ISO_8859_1) to b.getInt(p + 8) }
    private val larguras = tabelas.getValue("hmtx")
    private val comLargura = u16(tabelas.getValue("hhea") + 34)
    private val mapa = tabelas.getValue("cmap").let { c -> (0 until u16(c + 2)).map { c + b.getInt(c + 8 + 8 * it) }.first { u16(it) == 4 } }
    val usadas = TreeMap<Int, Char>()

    init { check(u16(tabelas.getValue("head") + 18) == 1000) { "A fonte do PDF precisa medir em milésimos" } }

    private fun desenho(c: Char): Int {
        val seg = u16(mapa + 6)
        val i = (0 until seg step 2).first { c.code <= u16(mapa + 14 + it) }
        val comeco = u16(mapa + 16 + seg + i)
        if (c.code < comeco) return 0
        val soma = u16(mapa + 16 + 2 * seg + i)
        val p = mapa + 16 + 3 * seg + i
        if (u16(p) == 0) return (c.code + soma) and 0xFFFF
        val d = u16(p + u16(p) + 2 * (c.code - comeco))
        return if (d == 0) 0 else (d + soma) and 0xFFFF
    }

    fun larguraDe(d: Int) = u16(larguras + 4 * minOf(d, comLargura - 1))
    fun largura(c: Char) = larguraDe(desenho(c))
    fun usa(texto: String) = texto.map { c -> desenho(c).also { usadas.putIfAbsent(it, c) } }.joinToString("", "<", ">") { "%04X".format(it) }
}

private fun arquivo(paginas: List<ByteArray>, f: Fonte, titulo: String): ByteArray {
    val saida = ByteArrayOutputStream()
    val onde = mutableListOf<Int>()
    fun texto(s: String) = saida.write(s.toByteArray(Charsets.ISO_8859_1))
    fun objeto(dicionario: String, dados: ByteArray? = null) {
        onde += saida.size()
        texto("${onde.size} 0 obj\n")
        if (dados == null) texto("<<$dicionario>>") else {
            val junto = ByteArrayOutputStream().also { z -> DeflaterOutputStream(z).use { it.write(dados) } }.toByteArray()
            texto("<<$dicionario/Filter/FlateDecode/Length ${junto.size}>>\nstream\n"); saida.write(junto); texto("\nendstream")
        }
        texto("\nendobj\n")
    }
    val utf16 = { s: String -> "<FEFF" + s.map { "%04X".format(it.code) }.joinToString("") + ">" }
    texto("%PDF-1.7\n%\u00E2\u00E3\u00CF\u00D3\n")
    objeto("/Type/Catalog/Pages 2 0 R/Lang(pt-BR)/ViewerPreferences<</DisplayDocTitle true>>")
    objeto("/Type/Pages/Count ${paginas.size}/Kids[${paginas.indices.joinToString(" ") { "${9 + 2 * it} 0 R" }}]")
    objeto("/Type/Font/Subtype/Type0/BaseFont/Archivo/Encoding/Identity-H/DescendantFonts[4 0 R]/ToUnicode 6 0 R")
    objeto("/Type/Font/Subtype/CIDFontType2/BaseFont/Archivo/CIDSystemInfo<</Registry(Adobe)/Ordering(Identity)/Supplement 0>>/FontDescriptor 5 0 R/CIDToGIDMap/Identity/W[${f.usadas.keys.joinToString(" ") { "$it[${f.larguraDe(it)}]" }}]")
    objeto("/Type/FontDescriptor/FontName/Archivo/Flags 4/FontBBox[-246 -406 1315 1092]/ItalicAngle 0/Ascent 878/Descent -210/CapHeight 686/StemV 88/FontFile2 7 0 R")
    objeto(
        "", (
            "/CIDInit /ProcSet findresource begin 12 dict begin begincmap /CMapName /Letras def /CMapType 2 def\n1 begincodespacerange <0000> <FFFF> endcodespacerange\n" +
                f.usadas.entries.chunked(100).joinToString("\n") { b -> "${b.size} beginbfchar\n" + b.joinToString("\n") { (d, c) -> "<%04X> <%04X>".format(d, c.code) } + "\nendbfchar" } +
                "\nendcmap CMapName currentdict /CMap defineresource pop end end"
            ).toByteArray(),
    )
    objeto("/Length1 ${f.bytes.size}", f.bytes)
    objeto("/Title ${utf16(titulo)}/Producer(Rolou)")
    paginas.forEachIndexed { i, p ->
        objeto("/Type/Page/Parent 2 0 R/MediaBox[0 0 ${LARGURA.toInt()} ${ALTURA.toInt()}]/Resources<</Font<</F 3 0 R>>>>/Contents ${10 + 2 * i} 0 R")
        objeto("", p)
    }
    val tabela = saida.size()
    texto("xref\n0 ${onde.size + 1}\n0000000000 65535 f \n" + onde.joinToString("") { "%010d 00000 n \n".format(it) })
    texto("trailer\n<</Size ${onde.size + 1}/Root 1 0 R/Info 8 0 R>>\nstartxref\n$tabela\n%%EOF\n")
    return saida.toByteArray()
}
