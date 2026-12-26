package rolou.resumo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import rolou.dados.Fala
import rolou.dados.Pessoa
import rolou.dados.Sessao
import rolou.dados.Transcricao

class BasicoTest {
    private val t = Transcricao(
        listOf(Pessoa(1, "Mestre"), Pessoa(2)),
        listOf(
            Fala(5.0, 9.0, "A ponte de Ormuã cede.", 1),
            Fala(10.0, 12.0, "Descemos pelo poço de ormua, então.", 2),
            Fala(300.0, 301.0, null, 1),
            Fala(302.0, 306.0, "Ormuãzinha não é Ormuã.", 1),
        ),
    )
    private val s = Sessao(campanha = "", nome = "S", inicio = 0, segundos = 400.0, marcas = listOf(12.5, 200.0))

    @Test fun `momento leva a fala que acabou de acontecer`() {
        val m = resumoBasico(s, t, emptyList()).momentos
        assertEquals("Mestre: A ponte de Ormuã cede.\nPessoa 2: Descemos pelo poço de ormua, então.", m[0].texto)
        assertEquals(5.0, m[0].em)
        assertEquals("Pessoa 2: Descemos pelo poço de ormua, então.", m[1].texto, "longe de tudo, vale a última fala antes da marca")
    }

    @Test fun `conta nomes sem ligar para acento e sem contar pedaco de palavra`() {
        val n = resumoBasico(s, t, listOf("Ormuã", "Ilka")).nomes
        assertEquals(listOf("Ormuã"), n.map { it.nome })
        assertEquals(listOf(5.0, 10.0, 302.0), n[0].em)
    }

    @Test fun `tempo de fala soma por pessoa e fecha em 1`() {
        val p = resumoBasico(s, t, emptyList()).participacao
        assertEquals(listOf<Int?>(1, 2), p.map { it.pessoa })
        assertEquals(listOf(9.0, 2.0), p.map { it.segundos })
        assertEquals(1.0, p.sumOf { it.fracao }, 1e-9)
    }

    @Test fun `linha do tempo aponta silencio longo e vai do inicio ao fim em ordem`() {
        val l = resumoBasico(s, t, listOf("Ormuã")).linhaDoTempo
        assertEquals("Início da gravação", l.first().texto)
        assertEquals(400.0 to "Fim da gravação", l.last().let { it.em to it.texto })
        assertTrue(l.any { it.em == 12.0 && it.texto == "Sem fala por 4 min" }, l.joinToString { it.texto })
        assertEquals(l.map { it.em }.sorted(), l.map { it.em })
    }

    @Test fun `sessao sem nenhuma fala nao quebra`() {
        val r = resumoBasico(s, Transcricao(), listOf("Ormuã"))
        assertEquals(listOf("Sem fala neste ponto", "Sem fala neste ponto"), r.momentos.map { it.texto })
        assertTrue(r.participacao.isEmpty() && r.nomes.isEmpty())
        assertTrue(r.linhaDoTempo.any { it.texto == "Sem fala por 6 min" })
    }

    @Test fun `busca acha com acento, sem acento e no meio da palavra`() {
        assertEquals(listOf(8..12), acha("Até a do ÉTICO", "etico").map { it.first - 1..it.last - 1 })
        assertEquals(2, acha("poço, POCO", "poço").size)
        assertEquals(emptyList(), acha("poço", "  "))
        assertEquals(1, acha("Ormuãzinha", "ormua").size)
    }
}
