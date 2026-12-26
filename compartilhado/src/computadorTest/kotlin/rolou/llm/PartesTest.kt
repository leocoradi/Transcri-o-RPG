package rolou.llm

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import rolou.dados.Diario
import rolou.dados.DiscoRecusou
import rolou.dados.Fala
import rolou.dados.Pessoa
import rolou.dados.Transcricao
import rolou.rede.RespostaRuim
import rolou.resumo.Assunto
import rolou.resumo.narrativo

class PartesTest {
    private val pasta = createTempDirectory("rolou").toFile()
    @AfterTest fun limpa() { pasta.deleteRecursively() }

    /** Quatro horas de conversa: 3000 falas de umas 90 letras. */
    private val longa = Transcricao(
        listOf(Pessoa(1, "Marina Souza"), Pessoa(2)),
        List(3000) { i -> Fala(i * 4.8, i * 4.8 + 4, if (i % 50 == 7) null else "fala de número $i com palavras suficientes para parecer uma conversa de mesa", i % 2 + 1) },
    )
    private val falasDe = Regex("""(?m)^(\d+) (?:Pessoa \d|Alguém): """)
    private fun Pedido.falas() = falasDe.findAll(pergunta).map { it.groupValues[1].toInt() }.toList()

    private fun partes(t: Transcricao = longa, f: Funcao = Funcao.Resumo, glossario: List<String> = listOf("Ormuã", "Tadeu")) = EmPartes(f, Diario(File(pasta, "x.jsonl")), t, glossario)
    private fun EmPartes.envia(s: Servidor, segue: () -> Boolean = { true }, andou: (Int, Int) -> Unit = { _, _ -> }) = envia(Conta(Provedor.OpenAI, "segredo-de-teste", s.endereco), "m", segue, 1, andou)

    /** Um acontecimento por parte, na primeira fala dela. */
    private fun Pedido.resumo() = 200 to comoOpenAI("""{"acontecimentos":[{"fala":${falas().first()},"texto":"parte que começa em ${falas().first()}"}],"npcs":[],"lugares_e_itens":[],"decisoes":[],"pontas_soltas":[],"fora_do_jogo":[]}""")

    @Test fun `divide, envia tudo uma vez na ordem e junta`() = Servidor { it.resumo() }.use { s ->
        val p = partes()
        val previstas = p.faltam()
        assertTrue(previstas > 1, "o texto de teste precisa de mais de uma parte")
        val andamento = mutableListOf<Pair<Int, Int>>()
        p.envia(s) { a, b -> andamento += a to b }
        assertEquals((0 until 3000).toList(), s.pedidos.flatMap { it.falas() })
        assertEquals(List(previstas) { it + 1 to previstas }, andamento)
        assertEquals(0, p.faltam())
        val n = narrativo(p.feitas()).getValue(Assunto.Acontecimentos)
        assertEquals(s.pedidos.map { it.falas().first() }, n.map { it.fala })
        val tamanhos = s.pedidos.map { it.pergunta.length }
        assertTrue(tamanhos.max() - tamanhos.min() < 8_000, "partes de tamanho parecido: $tamanhos")
    }

    @Test fun `o nome das pessoas da mesa nao sai do aparelho, o glossario sai`() = Servidor { it.resumo() }.use { s ->
        partes().envia(s)
        assertTrue(s.pedidos.none { "Marina" in it.texto })
        assertTrue(s.pedidos.all { "Glossário da campanha: Ormuã, Tadeu." in it.pergunta })
        assertContains(s.pedidos.first().pergunta, "\n7 Pessoa 2: [inaudível]\n")
    }

    @Test fun `falha na segunda parte guarda a primeira e continua dali`() {
        var fora = true
        Servidor { p -> if (fora && p.falas().first() > 0) 500 to "" else p.resumo() }.use { s ->
            assertFailsWith<RespostaRuim> { partes().envia(s) }
            assertEquals(1, partes().feitas().size)
            assertEquals(4, s.pedidos.size, "a parte que falhou foi tentada três vezes")
            fora = false
            s.pedidos.clear()
            val andamento = mutableListOf<Pair<Int, Int>>()
            partes().envia(s) { a, b -> andamento += a to b }
            assertEquals(2, andamento.first().first)
            assertEquals((0 until 3000).toList(), (0..partes().feitas().first().ate) + s.pedidos.flatMap { it.falas() })
        }
    }

    @Test fun `texto grande demais ou resposta cortada diminui a parte sem perder nem repetir fala`() {
        for (recusa in listOf<Pair<Int, String>>(413 to "", 400 to "", 200 to comoOpenAI("{", "length"))) {
            File(pasta, "x.jsonl").delete()
            val aceitas = mutableListOf<Int>()
            Servidor { p -> if (p.pergunta.length > 20_000) recusa else { aceitas += p.falas(); p.resumo() } }.use { partes().envia(it) }
            assertEquals((0 until 3000).toList(), aceitas, "$recusa")
        }
    }

    @Test fun `plano com poucos tokens por minuto recebe pedidos que cabem nele`() {
        val aceitas = mutableListOf<Int>()
        // Conta como o plano gratuito da Groq pode contar: o que vai mais o espaço reservado para a resposta, até 8 mil.
        Servidor { p ->
            val pedidos = p.texto.length / 3.5 + p.dados.getValue("max_completion_tokens").jsonPrimitive.int
            val i = p.falas().first()
            // Cada parte traz gente e lugar novos: o que já se sabe cresce, e o pedido tem de continuar cabendo.
            fun nota(nome: String = "") = """{"fala":$i,$nome"texto":"${"o que se sabe disso até agora ".repeat(4)}"}"""
            if (pedidos > 8_000) 413 to "" else {
                aceitas += p.falas()
                200 to comoOpenAI("""{"acontecimentos":[${List(4) { nota() }.joinToString()}],"npcs":[${nota("\"nome\":\"Ferreiro $i\",")}],"lugares_e_itens":[${nota("\"nome\":\"Torre $i\",")}],"pontas_soltas":[${List(5) { nota() }.joinToString()}]}""")
            }
        }.use { partes().envia(it) }
        assertEquals((0 until 3000).toList(), aceitas)
    }

    @Test fun `diario estragado recomeca em vez de travar`() = Servidor { it.resumo() }.use { s ->
        File(pasta, "x.jsonl").writeText("isto não é json\n")
        assertEquals(emptyList(), partes().feitas())
        partes().envia(s)
        assertEquals((0 until 3000).toList(), s.pedidos.flatMap { it.falas() })
    }

    @Test fun `ler o diario enquanto ele cresce nao perde linha`() {
        val arquivo = File(pasta, "y.jsonl")
        val linha = "z".repeat(200_000)
        val escreve = Thread { repeat(40) { Diario(arquivo).anota(linha) } }.apply { start() }
        while (escreve.isAlive) assertTrue(Diario(arquivo).linhas().all { it.length == linha.length })
        assertEquals(40, Diario(arquivo).linhas().size)
    }

    @Test fun `linha cortada no meio de uma letra some e as outras ficam`() {
        val arquivo = File(pasta, "z.jsonl")
        Diario(arquivo).anota("ação")
        arquivo.appendBytes("maçã".toByteArray().copyOf(3))
        assertEquals(listOf("ação"), Diario(arquivo).linhas())
        Diario(arquivo).anota("fim")
        assertEquals("ação\nfim\n", arquivo.readText())
    }

    @Test fun `disco cheio nao se passa por queda de rede`() = Servidor { it.resumo() }.use { s ->
        val e = assertFailsWith<DiscoRecusou> { EmPartes(Funcao.Resumo, Diario(File(pasta, "nao/existe.jsonl")), longa, emptyList()).envia(s) }
        assertContains(motivo(e, Provedor.OpenAI, "m"), "espaço livre")
    }

    @Test fun `erro que nao depende do tamanho para logo`() {
        for (codigo in listOf(401, 403, 404)) Servidor { codigo to "" }.use { s ->
            assertEquals(codigo, assertFailsWith<RespostaRuim> { partes().envia(s) }.codigo)
            assertEquals(1, s.pedidos.size)
        }
        Servidor { 400 to "" }.use { s ->
            assertFailsWith<RespostaRuim> { partes().envia(s) }
            assertTrue(s.pedidos.size <= 5, "pedido inválido não pode insistir para sempre: ${s.pedidos.size}")
        }
        Servidor { 200 to comoOpenAI("", "content_filter") }.use { s -> assertFailsWith<Recusa> { partes().envia(s) }; assertEquals(1, s.pedidos.size) }
    }

    @Test fun `parar no meio guarda a parte que ja voltou`() = Servidor { it.resumo() }.use { s ->
        partes().envia(s, { s.pedidos.size < 1 })
        assertEquals(1, partes().feitas().size)
        assertTrue(partes().faltam() > 0)
    }

    @Test fun `no computador, parar larga a parte na hora e continuar refaz so ela`() {
        val vez = java.util.concurrent.atomic.AtomicInteger()
        val pensando = java.util.concurrent.CountDownLatch(1)
        val volta = java.util.concurrent.CountDownLatch(1)
        Servidor(atende = ollama("""{"name":"m:latest"}""") { p ->
            // A segunda parte demora: é nela que a pessoa desiste.
            if (vez.incrementAndGet() == 2) { pensando.countDown(); volta.await() }
            """{"acontecimentos":[{"fala":${p.falas().first()},"texto":"x"}],"npcs":[],"lugares_e_itens":[],"decisoes":[],"pontas_soltas":[],"fora_do_jogo":[]}"""
        }).use { s ->
            val conta = Conta(Provedor.Local, "", s.endereco)
            fun p() = EmPartes(Funcao.Resumo, Diario(File(pasta, "x.jsonl")), longa, emptyList(), Provedor.Local.porParte)
            var parar = false
            var erro: Throwable? = null
            val envio = kotlin.concurrent.thread { try { p().envia(conta, "m", { !parar }, 1) { _, _ -> } } catch (e: Throwable) { erro = e } }
            pensando.await()
            parar = true
            conta.larga()
            envio.join(3_000)
            assertFalse(envio.isAlive, "continuou esperando o modelo")
            assertEquals(null, erro)
            assertEquals(1, p().feitas().size)
            volta.countDown()
            s.pedidos.clear()
            p().envia(conta, "m", { true }, 1) { _, _ -> }
            assertEquals(0, p().faltam())
            val falas = s.pedidos.filter { it.caminho.endsWith("/chat") }
            assertEquals((p().feitas().first().ate + 1 until 3000).toList(), falas.flatMap { it.falas() })
            assertTrue(falas.all { it.pergunta.length < 26_000 }, "partes menores no computador: ${falas.maxOf { it.pergunta.length }}")
        }
    }

    @Test fun `cada parte conhece o que veio antes`() = Servidor { p ->
        200 to comoOpenAI("""{"acontecimentos":[{"fala":${p.falas().first()},"texto":"Desceram o poço."}],"npcs":[{"fala":${p.falas().first()},"nome":"Tadeu","texto":"Faroleiro."}],"lugares_e_itens":[],"decisoes":[],"pontas_soltas":[{"fala":${p.falas().first()},"texto":"Quem apagou a lanterna?"}],"fora_do_jogo":[]}""")
    }.use { s ->
        partes().envia(s)
        assertFalse("Das partes anteriores" in s.pedidos.first().pergunta)
        for (p in s.pedidos.drop(1)) for (x in listOf("Das partes anteriores", "Desceram o poço.", "Faroleiro.", "Quem apagou a lanterna?")) assertContains(p.pergunta, x)
    }

    @Test fun `custo cresce com o texto, some quando acaba e usa o preco da pessoa`() = Servidor { it.resumo() }.use { s ->
        val u = Uso("c", "m", 2.0, 10.0)
        val curta = Transcricao(longa.pessoas, longa.falas.take(100))
        assertTrue(partes(curta).custo(u) < partes().custo(u))
        assertEquals(partes().custo(u) * 2, partes().custo(u.copy(entrada = 4.0, saida = 20.0)), 1e-9)
        // 3000 falas com cerca de 265 mil letras, 5 partes, na conta feita à mão: 77 mil tokens de entrada e 36 mil de saída.
        assertEquals(0.52, partes().custo(u), 0.05)
        partes().envia(s)
        assertEquals(0.0, partes().custo(u))
    }

    @Test fun `corte nas bordas`() {
        assertEquals(emptyList(), corta(emptyList(), 0, 100))
        assertEquals(listOf(0), corta(listOf("a"), 0, 100))
        assertEquals(listOf(2), corta(listOf("a", "b", "c"), 0, 100))
        assertEquals(listOf(2), corta(listOf("a", "b", "c"), 2, 100))
        assertEquals(emptyList(), corta(listOf("a", "b", "c"), 3, 100))
        val linhas = List(1000) { "x".repeat(it % 90) }
        for (limite in listOf(100, 777, 5000, 1_000_000)) corta(linhas, 0, limite).let { c ->
            assertEquals(999, c.last(), "a última fala entra")
            assertEquals(c.sorted().distinct(), c)
        }
    }
}
