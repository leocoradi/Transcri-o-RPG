package rolou.exporta

import java.io.File
import java.util.zip.InflaterInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import rolou.dados.Fala
import rolou.dados.Pessoa
import rolou.dados.Sessao
import rolou.dados.Transcricao
import rolou.resumo.resumoBasico

class ExportaTest {
    private val t = Transcricao(
        listOf(Pessoa(1, "Mestre_1"), Pessoa(2)),
        listOf(Fala(4331.0, 4335.0, "A ponte de Ormuã cede.", 1), Fala(4360.0, 4362.0, "*Rolei* 17 <e> agora?", 2), Fala(4366.0, 4367.0, null, null)),
    )
    private val s = Sessao(campanha = "", nome = "A travessia", inicio = 0, segundos = 4400.0, marcas = listOf(4362.0))
    private val doc = Documento("A travessia", "Costa de Ormuã, 1 h 13 min", partes(t) + partes(resumoBasico(s, t, listOf("Ormuã")), t))

    @Test fun `txt traz tempo, quem falou e o inaudivel`() {
        val x = doc.txt()
        assertTrue(x.startsWith("A travessia\nCosta de Ormuã, 1 h 13 min\n\nTRANSCRIÇÃO\n\n[1:12:11] Mestre_1: A ponte de Ormuã cede.\n"), x)
        assertTrue("[1:12:46] Voz não identificada: [inaudível]\n" in x, x)
        assertTrue("- [1:12:11] Ormuã, 1 vez: 1:12:11\n" in x, x)
        assertTrue("- Mestre_1: 4 s, 57%\n" in x, x)
        assertTrue("- [1:12:40] Pessoa 2: *Rolei* 17 <e> agora?\n" in x, x)
    }

    @Test fun `markdown nao deixa a fala virar formatacao`() {
        val x = doc.markdown()
        assertTrue("# A travessia\n" in x && "\n## Transcrição\n" in x && "\n### Tempo de fala\n" in x, x)
        assertTrue("**1:12:11 Mestre\\_1:** A ponte de Ormuã cede.\n" in x, x)
        assertTrue("\\*Rolei\\* 17 \\<e> agora?" in x, x)
        val perigo = Documento("1. Começo", "-", listOf(Parte("# x", listOf(Item(null, "# a"), Item(null, "3. b"), Item(null, "- c\n> d")))))
        assertEquals("# 1\\. Começo\n\n-\n\n### \\# x\n\n- \\# a\n- 3\\. b\n- \\- c  \n  \\> d\n", perigo.markdown())
    }

    /** Desfaz o PDF pelo mesmo caminho de um leitor: tabela de posições, objetos comprimidos e mapa de letras. */
    private fun paginas(pdf: ByteArray): List<String> {
        val bruto = String(pdf, Charsets.ISO_8859_1)
        val tabela = bruto.substringAfterLast("startxref\n").substringBefore("\n").toInt()
        val onde = Regex("(\\d{10}) 00000 n ").findAll(bruto.substring(tabela)).map { it.groupValues[1].toInt() }.toList()
        val objetos = onde.mapIndexed { i, p ->
            assertTrue(bruto.startsWith("${i + 1} 0 obj\n", p), "objeto ${i + 1} fora do lugar")
            val o = bruto.substring(p, bruto.indexOf("endobj", p))
            if ("stream" !in o) o else String(InflaterInputStream(o.substringAfter("stream\n").toByteArray(Charsets.ISO_8859_1).inputStream()).readBytes(), Charsets.ISO_8859_1)
        }
        val letras = Regex("<(\\w{4})> <(\\w{4})>").findAll(objetos[5].substringAfter("beginbfchar")).associate { it.groupValues[1] to it.groupValues[2].toInt(16).toChar() }
        return (9 until objetos.size step 2).map { p ->
            objetos[p].lines().joinToString("\n") { l -> Regex("<(\\w*)>").findAll(l).flatMap { it.groupValues[1].chunked(4) }.map { letras.getValue(it) }.joinToString("") }
        }
    }

    private val fonte = File("src/commonMain/composeResources/files/pdf.ttf").readBytes()

    @Test fun `pdf guarda o texto com acentos`() {
        val pdf = doc.pdf(fonte)
        File("build/telas").apply { mkdirs() }.resolve("exemplo.pdf").writeBytes(pdf) // para conferir em outro leitor
        val x = paginas(pdf).single()
        assertTrue("1:12:11  Mestre_1  A ponte de Ormuã cede." in x, x)
        assertTrue("Voz não identificada  [inaudível]" in x, x)
    }

    @Test fun `pdf de sessao longa quebra linhas e paginas sem perder fala`() {
        val falas = List(3000) { Fala(it * 5.0, it * 5.0 + 4, "Fala número $it, comprida o bastante para passar de uma linha só na página e obrigar a quebra no lugar certo.", 1 + it % 5) }
        val longa = Transcricao(List(5) { Pessoa(it + 1) }, falas)
        val ini = System.nanoTime()
        val pdf = Documento("Longa", "", partes(longa)).pdf(fonte)
        println("PDF de 3000 falas: ${pdf.size / 1024} KB em ${(System.nanoTime() - ini) / 1_000_000} ms")
        val tudo = paginas(pdf).also { assertTrue(it.size > 100, "${it.size} páginas") }.joinToString(" ").replace(Regex("\\s+"), " ")
        for (f in falas) assertTrue(f.texto!! in tudo, f.texto)
    }

    @Test fun `palavra maior que a linha e cortada, e titulo vazio nao quebra`() {
        val x = paginas(Documento("", "", listOf(Parte("P", listOf(Item(null, "x".repeat(300)))))).pdf(fonte)).single()
        assertEquals(300, x.count { it == 'x' })
        assertTrue(x.lines().count { 'x' in it } > 2)
    }
}
