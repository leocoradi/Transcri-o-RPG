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
import rolou.dados.Fala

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

    private fun corrige(texto: String, glossario: List<String>) = corrigeNomes(texto, glossario, comuns(listOf(texto)))

    @Test fun `nomes do glossario`() {
        val g = listOf("Kaelthar", "Vaelindra", "Grumbak", "Ysolde", "Pedra Rúnica", "Ferro-Velho", "Eldrin", "Thornhelm")
        assertEquals("O Kaelthar chamou a Vaelindra.", corrige("O Kailtar chamou a Vailindra.", g))
        assertEquals("falar com a Ysolde sobre a Pedra Rúnica", corrige("falar com a Isolde sobre a pedra rúnica", g))
        assertEquals("O capitão do Ferro-Velho, o Grumbak!", corrige("O capitão do ferro velho, o Grumbach!", g))
        assertEquals("Eldrin olhou, Eldrin falou.", corrige("Eldrino olhou, Eldrin falou.", g))
        assertEquals("A gente vende pedra e torneio.", corrige("A gente vende pedra e torneio.", g))
        assertEquals("Quem bateu? Foi o Keenn. Quem?", corrige("Quem bateu? Foi o Quen. Quem?", listOf("Keenn")))
        assertEquals("O Halvdan e o Oryndel são primos.", corrige("O Alvdan e o Orindel são primos.", listOf("Halvdan", "Oryndel")))
        assertEquals("A Elowen viu a Morwenna à noite.", corrige("A Elowen viu a Morvena à noite.", listOf("Elowen", "Morwenna")))
        assertEquals("E o Oskar Pé-de-Vento foi atrás.", corrige("E o Oscar pé de vento foi atrás.", listOf("Oskar Pé-de-Vento")))
        assertEquals("Chamou a Rainha e a Rúnia.", corrige("Chamou a Rainha e a Runia.", listOf("Rúnia")))
        assertEquals("procuro uma passagem para Umbrafel", corrige("procuro uma passagem para um Brafel", listOf("Umbrafel")))
        assertEquals("", corrige("", g))
        assertEquals("sem glossário", corrige("sem glossário", emptyList()))
    }

    @Test fun `personagem com nome de palavra comum nao troca a palavra`() {
        val g = listOf("Sera", "Vera", "Myra", "Hespera", "Amira", "Corvo")
        val texto = "Será que ele vem? Acho que será difícil. Você verá. Perdi a mira. Espera aí, espera! A Sera viu a Mira com o corvo."
        assertEquals("Será que ele vem? Acho que será difícil. Você verá. Perdi a mira. Espera aí, espera! A Sera viu a Myra com o Corvo.", corrige(texto, g - "Amira"))
        assertEquals("Perdi a mira. A mira falhou.", corrige("Perdi a mira. A mira falhou.", g))
        // A mesma palavra em outra fala da sessão também conta.
        assertEquals(listOf("Espera aí.", "Quem espera?"), montaTranscricao(listOf(Trecho(0.0, 1.0, "Espera aí."), Trecho(1.0, 2.0, "Quem espera?")), emptyList(), g).falas.map { it.texto })
    }

    @Test fun `nome que a lista puxou nao soa como o que foi dito`() {
        for ((nome, ouvido) in listOf("Kharzun" to "Carson quebrou a", "Zorgath" to "Zurgata em Tornhão", "Oryndel" to "Urundel leu", "Quellis" to "Kelis e o", "17" to "17 no dado"))
            assertTrue(soaComo(nome, ouvido), nome)
        for ((nome, ouvido) in listOf("Kharzun" to "Kelis e o Pihus", "Sylvar" to "Seu rádio de pilha", "Oryndor," to "O Alip fechou", "Lirael" to ""))
            assertFalse(soaComo(nome, ouvido), nome)
    }

    @Test fun `leitura sem a lista para onde volta a dizer o mesmo`() {
        val marca0 = 100
        // 1 2 [3 4] 5 6 7 [marca] 8: o trecho 3 4 foi reprovado.
        val texto = listOf(1, 2, 3, 4, 5, 6, 7, 110, 8)
        assertNull(reencontro(listOf(30), texto, 4, marca0))
        assertNull(reencontro(listOf(30, 5), texto, 4, marca0))
        assertEquals(5, reencontro(listOf(30, 5, 6), texto, 4, marca0))
        assertEquals(6, reencontro(listOf(30, 6, 7), texto, 4, marca0))
        assertEquals(7, reencontro(listOf(30, 31, 105), texto, 4, marca0))
        assertNull(reencontro(listOf(30, 31, 32), texto, 4, marca0))
        assertNull(reencontro(listOf(30, 105), texto, 8, marca0))
        assertNull(reencontro(listOf(30, 105), texto, 9, marca0))
        assertNull(reencontro(listOf(1, 2), List(20) { 9 } + listOf(1, 2), 0, marca0))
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

    @Test fun `inaudivel em sequencia vira um so, sem misturar pessoas nem engolir a pausa`() {
        val laco = List(17) { Trecho(3.0, 3.0, null) }
        val r = montaTranscricao(
            listOf(Trecho(0.0, 1.8, null), Trecho(2.0, 2.8, null)) + laco + listOf(Trecho(3.2, 5.0, "Eu desço."), Trecho(5.0, 6.0, null), Trecho(9.0, 10.0, null), Trecho(10.0, 12.0, null)),
            listOf(Turno(0.0, 10.0, 1), Turno(10.0, 12.0, 2)), emptyList(),
        )
        assertEquals(
            listOf(Fala(0.0, 3.0, null, 1), Fala(3.2, 5.0, "Eu desço.", 1), Fala(5.0, 6.0, null, 1), Fala(9.0, 10.0, null, 1), Fala(10.0, 12.0, null, 2)),
            r.falas,
        )
    }
}
