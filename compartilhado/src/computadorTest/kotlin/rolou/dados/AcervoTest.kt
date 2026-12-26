package rolou.dados

import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import rolou.audio.GravaBlocos
import rolou.audio.TAXA

/** Faz o disco recusar a ficha da sessão, como faria se estivesse cheio. */
internal fun recusa(pasta: File) = check(File(pasta, "sessao.json.novo").mkdir())

class AcervoTest {
    private val raiz = createTempDirectory("rolou").toFile()

    @AfterTest fun limpa() { raiz.deleteRecursively() }

    @Test fun `gravacao interrompida volta como sessao pronta para transcrever`() {
        val a = Acervo(raiz)
        val s = Sessao(campanha = "c", nome = "Sessão 1", inicio = 1)
        a.salva(s)
        GravaBlocos(a.pastaSom(s.id)).escreve(ShortArray(TAXA * 70))
        val volta = Acervo(raiz).sessoes.value.single()
        assertEquals(Etapa.Parada, volta.etapa)
        assertEquals(70.0, volta.segundos)
        assertNotNull(volta.aviso)
    }

    @Test fun `transcricao interrompida nao recomeca sozinha`() {
        val a = Acervo(raiz)
        a.salva(Sessao(id = "x", campanha = "c", nome = "x", inicio = 1, etapa = Etapa.Vozes))
        assertEquals(Etapa.Parada, Acervo(raiz).sessoes.value.single().etapa)
    }

    @Test fun `ficha estragada nao esconde o audio`() {
        val a = Acervo(raiz)
        a.salva(Sessao(id = "x", campanha = "c", nome = "x", inicio = 1, etapa = Etapa.Pronta))
        GravaBlocos(a.pastaSom("x")).use { it.escreve(ShortArray(TAXA)) }
        File(raiz, "sessoes/x/sessao.json").writeText("{")
        File(raiz, "sessoes/lixo").mkdirs()
        val volta = Acervo(raiz).sessoes.value.single()
        assertEquals("Sessão recuperada" to 1.0, volta.nome to volta.segundos)
    }

    @Test fun `campanhas estragadas nao impedem o app de abrir`() {
        File(raiz, "campanhas.json").writeText("[{\"id\":")
        val a = Acervo(raiz)
        assertEquals(emptyList(), a.campanhas.value)
        a.salva(Campanha(nome = "Nova"))
        assertEquals("[{\"id\":", File(raiz, "campanhas.json.estragado").readText())
        assertEquals("Nova", Acervo(raiz).campanhas.value.single().nome)
    }

    @Test fun `com o disco cheio o app abre e deixa apagar`() {
        val a = Acervo(raiz)
        val s = Sessao(campanha = "c", nome = "x", inicio = 1)
        a.salva(s)
        GravaBlocos(a.pastaSom(s.id)).use { it.escreve(ShortArray(TAXA)) }
        recusa(a.pasta(s.id))
        val b = Acervo(raiz)
        assertEquals(Etapa.Parada to 1.0, b.sessoes.value.single().let { it.etapa to it.segundos })
        assertFailsWith<IOException> { b.muda(s.id) { it.copy(nome = "y") } }
        assertEquals("x", b.sessoes.value.single().nome, "o que a pessoa pediu e não coube não aparece como salvo")
        b.apaga(s.id)
        assertFalse(a.pasta(s.id).exists())
    }

    @Test fun `importacao so vira sessao quando termina`() {
        val a = Acervo(raiz)
        val s = Sessao(campanha = "", nome = "audio", inicio = 1, etapa = Etapa.Parada)
        assertFailsWith<IllegalStateException> { a.importa(s) { p -> GravaBlocos(p).use { it.escreve(ShortArray(10)) }; error("arquivo ruim") } }
        assertFailsWith<IOException> { a.importa(s) { it.mkdirs() } }
        assertEquals(emptyList(), File(raiz, "sessoes").list()!!.toList())
        a.importa(s) { p -> GravaBlocos(p).use { it.escreve(ShortArray(TAXA * 2)) } }
        assertEquals(2.0, Acervo(raiz).sessoes.value.single().segundos)
    }

    @Test fun `apagar a campanha solta as sessoes`() {
        val a = Acervo(raiz)
        a.salva(Campanha(id = "c", nome = "Véu"))
        a.salva(Sessao(id = "x", campanha = "c", nome = "x", inicio = 1, etapa = Etapa.Pronta))
        a.apagaCampanha("c")
        assertEquals("", Acervo(raiz).sessoes.value.single().campanha)
        assertEquals(emptyList(), Acervo(raiz).campanhas.value)
    }

    @Test fun `apagar tira audio, texto e a sessao da lista`() {
        val a = Acervo(raiz)
        val s = Sessao(campanha = "c", nome = "x", inicio = 1)
        a.salva(s)
        a.salva(s.id, Transcricao())
        GravaBlocos(a.pastaSom(s.id)).use { it.escreve(ShortArray(10)) }
        a.apaga(s.id)
        assertEquals(emptyList(), a.sessoes.value)
        a.muda(s.id) { it.copy(nome = "volta") }
        a.salva(s.id, Transcricao())
        assertEquals(emptyList(), File(raiz, "sessoes").list()!!.toList(), "nada volta ao disco depois de apagada")
    }

    @Test fun `arquivo novo pela metade nao estraga o antigo`() {
        val a = Acervo(raiz)
        a.salva(Campanha(id = "1", nome = "Véu"))
        File(raiz, "campanhas.json.novo").writeText("[{\"id\":")
        assertEquals("Véu", Acervo(raiz).campanhas.value.single().nome)
    }

    private val t = Transcricao(
        listOf(Pessoa(1), Pessoa(2, "Bia"), Pessoa(3)),
        listOf(Fala(0.0, 3.0, "a", 1), Fala(3.2, 7.0, "b", 1), Fala(7.0, 9.0, "c", 2), Fala(9.0, 21.0, "d", 1), Fala(21.0, 22.0, "e", 3)),
    )

    @Test fun `renomeia, junta e corrige autoria`() {
        assertEquals("Téo", t.renomeia(1, " Téo ").rotulo(1))
        assertEquals("Pessoa 1", t.renomeia(1, "  ").rotulo(1))
        val j = t.junta(1, 2)
        assertEquals("Bia", j.rotulo(1), "quem não tinha nome herda o da outra")
        assertEquals(listOf(1, 1, 1, 1, 3), j.falas.map { it.pessoa })
        assertFalse(j.pessoas.any { it.id == 2 })
        assertEquals(t, t.junta(1, 1))
        // O número que saiu aponta para quem ficou com as falas, mesmo depois de outra junção, e não é dado a mais ninguém.
        assertEquals(mapOf(2 to 1), j.viraram)
        assertEquals(mapOf(2 to 9, 1 to 9), j.corrigeAutor(0, 9).junta(9, 1).viraram)
        assertEquals(t.pessoas.maxOf { it.id } + 1, t.junta(1, t.pessoas.maxOf { it.id }).proxima)
        assertEquals(2, t.corrigeAutor(4, 2).falas[4].pessoa)
    }

    @Test fun `amostra tem de 5 a 10 segundos, ou menos para quem nunca falou tudo isso`() {
        assertEquals(9.0..19.0, t.amostra(1))
        assertEquals(7.0..9.0, t.amostra(2))
        assertNull(t.amostra(9))
    }
}
