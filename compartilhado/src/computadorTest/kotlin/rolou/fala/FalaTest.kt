package rolou.fala

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import rolou.audio.GravaBlocos
import rolou.audio.Som
import rolou.audio.TAXA

class FalaTest {
    private val pasta = createTempDirectory("rolou").toFile()

    @AfterTest fun limpa() { pasta.deleteRecursively() }

    private var sons = 0
    private fun som(segundos: Int, volume: (Int) -> Int = { 1000 }): Som {
        val p = File(pasta, "som${++sons}")
        GravaBlocos(p).use { g -> g.escreve(ShortArray(segundos * TAXA) { (if (it % 2 == 0) 1 else -1).times(volume(it)).toShort() }) }
        return Som(p)
    }

    private val sempreVoz = DetectorDeVoz { FloatArray(it.size / QUADRO) { 1f } }

    @Test fun `janelas cobrem tudo, em ordem e sem repetir`() {
        val s = som(100)
        val tamanhos = mutableListOf<Double>()
        val t = Transcritor(s, { x -> tamanhos += x.size / 16000.0; listOf(Trecho(0.0, x.size / 16000.0, "fala ${tamanhos.size}")) }, sempreVoz)
        val tudo = mutableListOf<Trecho>()
        var pos = 0L
        while (pos < s.amostras) t.janela(pos).let { tudo += it.trechos; pos = it.proxima }
        assertEquals(100.0, tamanhos.sum(), 0.01)
        assertTrue(tamanhos.all { it <= 29.0 })
        for ((a, b) in tudo.zipWithNext()) assertEquals(a.fim, b.ini, 0.01)
        assertEquals(tamanhos.indices.map { "fala ${it + 1}" }, tudo.map { it.texto })
    }

    @Test fun `corta no silencio`() {
        val s = som(40) { if (it in 22 * TAXA until 23 * TAXA) 0 else 1000 }
        assertEquals(22.5, Transcritor(s, { listOf(Trecho(0.0, it.size / 16000.0, "oi")) }, sempreVoz).janela(0).proxima / 16000.0, 0.5)
    }

    @Test fun `so musica nao vai para o modelo`() {
        val t = Transcritor(som(25), { error("não devia ouvir") }, { FloatArray(it.size / QUADRO) })
        assertEquals(emptyList(), t.janela(0).trechos)
    }

    @Test fun `volta para onde o modelo parou`() {
        val j = Transcritor(som(25), { listOf(Trecho(0.0, 9.0, "só o começo")) }, sempreVoz).janela(0)
        assertEquals(9.0, j.proxima / 16000.0, 0.01)
        assertEquals(1, j.trechos.size)
    }

    @Test fun `voz sem texto vira inaudivel`() {
        val j = Transcritor(som(20), { listOf(Trecho(0.0, 5.0, "oi"), Trecho(10.0, 20.0, "tchau")) }, sempreVoz).janela(0)
        val vazio = j.trechos.single { it.texto == null }
        assertTrue(vazio.ini in 5.0..6.0 && vazio.fim in 9.0..10.0)
        val nada = Transcritor(som(10), { emptyList() }, sempreVoz).janela(0)
        assertNull(nada.trechos.single().texto)
        assertEquals(10L * TAXA, nada.proxima)
    }

    @Test fun `trecho em que nada saiu e ouvido de novo em pedaco menor`() {
        val tamanhos = mutableListOf<Double>()
        val j = Transcritor(som(60), { x -> tamanhos += x.size / 16000.0; if (tamanhos.size == 1) emptyList() else listOf(Trecho(0.0, x.size / 16000.0, "agora foi")) }, sempreVoz).janela(0)
        assertEquals(listOf("agora foi"), j.trechos.map { it.texto })
        assertTrue(tamanhos[0] >= 18 && tamanhos[1] in 5.0..10.0, "$tamanhos")
        assertEquals(tamanhos[1], j.proxima / 16000.0, 0.01)
        // Se nem assim sair, segue adiante: a transcrição não pode ficar presa no mesmo ponto.
        val nada = Transcritor(som(60), { emptyList() }, sempreVoz).janela(0)
        assertTrue(nada.proxima in 5L * TAXA..10L * TAXA && nada.trechos.single().texto == null)
    }

    @Test fun `percebe o laco no comeco`() {
        val fala = (1..40).toList()
        assertTrue(!emLaco(fala) && !emLaco(emptyList()) && !emLaco(listOf(5, 5, 5, 5)))
        assertTrue(emLaco(fala + List(15) { 7 }), "um pedaço só")
        assertTrue(emLaco(fala + List(8) { listOf(7, 8) }.flatten()), "é, é, é")
        assertTrue(emLaco(fala + List(4) { listOf(1, 2, 3, 4, 5, 6) }.flatten()), "frase inteira")
        assertTrue(!emLaco(fala + List(3) { listOf(7, 8) }.flatten()), "gagueira")
    }

    @Test fun `laco do modelo vira inaudivel e gagueira nao`() {
        fun um(t: String) = semRepeticao(listOf(Trecho(0.0, 1.0, t))).single().texto
        assertNull(um("E aí ele disse é, é, é, é, é, é, é, é"))
        assertNull(um("para ele, para ele, para ele, para ele que caiu"))
        assertEquals("vai, vai, vai, vai, vai, dezessete", um("vai, vai, vai, vai, vai, dezessete"))
        assertEquals(listOf(null, null, null, "fim"), semRepeticao(List(3) { Trecho(it * 1.0, it + 1.0, "Obrigado.") } + Trecho(3.0, 4.0, "fim")).map { it.texto })
    }

    @Test fun `percebe quando o modelo passou para o ingles`() {
        for (f in listOf("Bom, eu tenho a impressão seguinte, you I don't so probably jornalista because", "I'm formation specific for the journalists.", "The estrella who gave a trofé gave the sorriso.")) assertTrue(emIngles(f), f)
        for (f in listOf("", "Não.", "A gente vai jogar Curse of Strahd.", "Eu li The Lord of the Rings ontem, é muito bom.", "Dungeons and Dragons.", "Me passa o to do dia, for o caso.")) assertFalse(emIngles(f), f)
    }

    @Test fun `frase duvidosa vira inaudivel e palavra duvidosa so ela`() {
        fun ouve(vararg p: Pair<String, Double>) = comDuvida(p.map { Palavra(it.first, it.second) })
        assertNull(ouve("Agora" to 0.3, "tu" to 0.2, "te" to 0.3, "ama." to 0.1))
        assertEquals("O $INAUDIVEL caiu no poço.", ouve("O" to 0.9, "Oscar" to 0.1, "Pé" to 0.15, "caiu" to 0.9, "no" to 0.95, "poço." to 0.9))
        assertEquals("tirou dezessete", ouve("tirou" to 0.5, "dezessete" to 0.45))
    }

    @Test fun `nomes do glossario`() {
        val g = listOf("Kaelthar", "Vaelindra", "Grumbak", "Ysolde", "Pedra Rúnica", "Ferro-Velho", "Eldrin", "Thornhelm")
        assertEquals("O Kaelthar chamou a Vaelindra.", corrigeNomes("O Kailtar chamou a Vailindra.", g))
        assertEquals("falar com a Ysolde sobre a Pedra Rúnica", corrigeNomes("falar com a Isolde sobre a pedra rúnica", g))
        assertEquals("O capitão do Ferro-Velho, o Grumbak!", corrigeNomes("O capitão do ferro velho, o Grumbach!", g))
        assertEquals("Eldrin olhou, Eldrin falou.", corrigeNomes("Eldrino olhou, Eldrin falou.", g))
        assertEquals("A gente vende pedra e torneio.", corrigeNomes("A gente vende pedra e torneio.", g))
        assertEquals("Quem bateu? Foi o Keenn. Quem?", corrigeNomes("Quem bateu? Foi o Quen. Quem?", listOf("Keenn")))
        assertEquals("", corrigeNomes("", g))
        assertEquals("sem glossário", corrigeNomes("sem glossário", emptyList()))
    }

    private fun voz(vararg v: Float, seg: Double, em: Double) = VozLocal(v, listOf(Fatia(em, em + seg)))

    @Test fun `mesma voz fica com o mesmo numero em blocos diferentes`() {
        val t = juntaVozes(
            listOf(
                voz(0f, 1f, 0f, seg = 60.0, em = 5.0), voz(1f, 0f, 0f, seg = 40.0, em = 70.0),
                voz(0.95f, 0.1f, 0f, seg = 90.0, em = 300.0), voz(0.1f, 0.95f, 0f, seg = 20.0, em = 400.0),
                voz(0f, 0.9f, 0.4f, seg = 2.0, em = 500.0), voz(0f, 0f, 1f, seg = 3.0, em = 600.0),
            ),
        )
        assertEquals(listOf(1, 2, 2, 1, 1, 3), t.map { it.pessoa })
        assertEquals(emptyList(), juntaVozes(emptyList()))
    }

    @Test fun `fala vai para quem mais falou nela`() {
        val t = listOf(Turno(0.0, 4.0, 1), Turno(3.0, 10.0, 2))
        assertEquals(2, quemFalou(2.0, 8.0, t))
        assertEquals(2, quemFalou(11.0, 12.0, t))
        assertNull(quemFalou(20.0, 21.0, t))
    }

    @Test fun `continua do ponto em que parou, mesmo com a ultima linha cortada`() {
        val s = som(100)
        val p = Processador(pasta, s)
        var ouvidas = 0
        val t = Transcritor(s, { x -> ouvidas++; listOf(Trecho(0.0, x.size / 16000.0, "janela $ouvidas")) }, sempreVoz)
        p.transcreve(t, { ouvidas < 2 }) {}
        File(pasta, "texto.jsonl").appendText("{\"trechos\":[{\"ini\":4")
        val q = Processador(pasta, s)
        q.transcreve(t, { true }) {}
        val falas = q.monta(emptyList()).falas
        assertEquals(falas.indices.map { "janela ${it + 1}" }, falas.map { it.texto })
        assertEquals(100.0, falas.sumOf { it.fim - it.ini }, 0.01)
    }

    @Test fun `numera so quem falou e na ordem`() {
        val r = montaTranscricao(
            listOf(Trecho(5.0, 6.0, "b"), Trecho(0.0, 1.0, "a"), Trecho(50.0, 51.0, null)),
            listOf(Turno(0.0, 1.0, 7), Turno(2.0, 2.2, 4), Turno(5.0, 6.0, 2)), emptyList(),
        )
        assertEquals(listOf("a" to 1, "b" to 2, null to null), r.falas.map { it.texto to it.pessoa })
        assertEquals(listOf("Pessoa 1", "Pessoa 2"), r.pessoas.map { it.rotulo })
    }
}
