package rolou.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import rolou.Importando
import rolou.Rolou
import rolou.dados.Etapa
import rolou.dados.Fala
import rolou.dados.Motor
import rolou.dados.Pessoa
import rolou.dados.Transcricao
import rolou.dados.recusa
import rolou.llm.Funcao
import rolou.llm.Provedor
import rolou.llm.Servidor
import rolou.llm.comoOpenAI
import rolou.llm.ollama

/** O caminho de quem usa: toca nos botões da tela e confere o que ficou guardado em disco. */
@OptIn(ExperimentalTestApi::class)
class UsoTest {
    private val pasta = createTempDirectory("rolou").toFile()
    @AfterTest fun limpa() { pasta.deleteRecursively() }

    private fun SkikoComposeUiTest.espera(oque: String = "o esperado", quando: () -> Boolean) = waitUntil(oque, 8_000, quando)
    private fun SkikoComposeUiTest.aparece(texto: String) = espera(texto) { onAllNodesWithText(texto, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun SkikoComposeUiTest.toca(texto: String) = onNodeWithText(texto).performClick()
    private fun SkikoComposeUiTest.botao(nome: String) = onNodeWithContentDescription(nome).performClick()

    @Test fun `grava so depois do aviso, marca, encerra e pergunta de novo na proxima`() {
        val r = comSessoes(pasta)
        cena(r, listOf(Tela.Sessoes)) {
            botao("Gravar sessão")
            aparece("Avise a mesa")
            onNodeWithText("Começar a gravar").assertIsNotEnabled()
            toca("Todo mundo concordou")
            onNode(hasText("Nome da sessão") and hasSetTextAction()).performTextClearance()
            onNode(hasText("Nome da sessão") and hasSetTextAction()).performTextInput("A torre")
            onNodeWithText("Começar a gravar").assertIsEnabled().performClick()
            aparece("Pode apagar a tela")
            espera("bloco salvo") { (r.gravacao.value?.gravador?.estado?.value?.blocos ?: 0) >= 1 }
            toca("Marcar momento")
            aparece("Marcar momento (1)")
            aparece("Último bloco salvo")
            foto("gravando")
            botao("Pausar gravação")
            aparece("Gravação pausada")
            foto("gravando-pausada")
            botao("Continuar gravação")
            toca("Encerrar")
            aparece("Encerrar a gravação?")
            foto("encerrar")
            onAllNodesWithText("Encerrar").fetchSemanticsNodes().let { assertEquals(2, it.size) }
            onAllNodesWithText("Encerrar")[1].performClick()
            aparece("Ainda sem transcrição")
            botao("Voltar")
            botao("Gravar sessão")
            aparece("Avise a mesa")
            onNodeWithText("Todo mundo concordou").assertIsOff()
        }
        val s = r.acervo.sessoes.value.first()
        assertEquals("A torre" to "c1", s.nome to s.campanha)
        assertEquals(1, s.marcas.size)
        assertTrue(s.segundos > 60 && s.segundos == r.acervo.som(s.id).segundos, "${s.segundos} s")
        assertEquals(s, Rolou(AparelhoFalso(pasta)).acervo.sessoes.value.first(), "o que está em disco é o que estava na tela")
    }

    @Test fun `quem acabou de instalar consegue gravar`() {
        // No computador a pasta do app só passa a existir na primeira abertura.
        cena(Rolou(AparelhoFalso(pasta.resolve("novo/rolou"))), listOf(Tela.Sessoes, Tela.Nova)) {
            aparece("Bateria em 82%")
            toca("Todo mundo concordou")
            onNodeWithText("Começar a gravar").assertIsEnabled()
        }
    }

    @Test fun `gravacao que termina com o disco cheio aparece na lista`() {
        val r = comSessoes(pasta)
        r.grava("c1", "Sem espaço")
        val g = r.gravacao.value!!
        val ate = System.nanoTime() + 8_000_000_000
        while (g.gravador.estado.value.blocos == 0 && System.nanoTime() < ate) Thread.sleep(20)
        recusa(r.acervo.pasta(g.sessao))
        r.encerraGravacao()
        while (r.gravacao.value != null && System.nanoTime() < ate) Thread.sleep(20)
        assertNull(r.gravacao.value)
        val s = r.acervo.sessoes.value.first()
        assertEquals(Etapa.Parada to r.acervo.som(s.id).segundos, s.etapa to s.segundos)
        // Transcrever com o disco ainda cheio também só avisa.
        r.ajusta { it.copy(motor = Motor.Api) }
        r.transcreve(s.id)
        while (r.acervo.sessoes.value.first().aviso?.startsWith("Falta escolher") != true && System.nanoTime() < ate) Thread.sleep(20)
        assertEquals(Etapa.Parada, r.acervo.sessoes.value.first().etapa)
        assertTrue(r.acervo.sessoes.value.first().aviso.orEmpty().startsWith("Falta escolher"))
    }

    @Test fun `busca, filtra marcados e corrige quem falou`() {
        val r = comSessoes(pasta)
        cena(r, listOf(Tela.Sessoes, Tela.Sessao("s1"))) {
            aparece("A ponte cede")
            botao("Buscar na transcrição")
            onNodeWithText("Buscar na transcrição").performTextInput("poco")
            aparece("2 trechos")
            foto("busca")
            onAllNodesWithText("A ponte cede", substring = true).fetchSemanticsNodes().let { assertTrue(it.isEmpty(), "fala sem a palavra continua na lista") }
            botao("Fechar busca")
            toca("Só momentos marcados")
            espera("só as duas marcadas") { onAllNodesWithText("Eu tenho a corda", substring = true).fetchSemanticsNodes().isEmpty() }
            toca("Pessoa 2")
            aparece("Quem falou?")
            foto("quem-falou")
            onAllNodesWithText("Outra pessoa").onFirst().performClick()
            aparece("Pessoa 6")
        }
        val t = r.acervo.transcricao("s1")!!
        assertEquals(6, t.falas[1].pessoa)
        assertEquals(2, t.falas[6].pessoa, "a outra fala da Pessoa 2 não muda")
        assertEquals(6, r.acervo.sessoes.value.first { it.id == "s1" }.pessoas)
    }

    @Test fun `com a lista rolada, a busca aparece, mostra desde o primeiro achado e fecha onde estava`() {
        val r = comSessoes(pasta)
        r.acervo.salva("s1", Transcricao((1..5).map { Pessoa(it) }, List(80) { Fala(it.toDouble(), it + 1.0, if (it % 8 == 5) "O sino tocou $it vezes." else "Fala número $it.", 1 + it % 5) }))
        cena(r, listOf(Tela.Sessoes, Tela.Sessao("s1"))) {
            aparece("Fala número 0.")
            onNode(hasScrollToIndexAction()).performScrollToIndex(41)
            onNodeWithText("Fala número 40.").assertIsDisplayed()
            botao("Buscar na transcrição")
            onNodeWithText("Fala número 40.").assertIsDisplayed()
            onNodeWithText("Buscar na transcrição").assertIsDisplayed().assertIsFocused().performTextInput("sino")
            aparece("10 trechos")
            onNodeWithText("O sino tocou 5 vezes.").assertIsDisplayed()
            onNode(hasScrollToIndexAction()).performScrollToIndex(4)
            onNodeWithText("O sino tocou 21 vezes.").assertIsDisplayed()
            botao("Fechar busca")
            aparece("Fala número 22.")
            onNodeWithText("O sino tocou 21 vezes.").assertIsDisplayed()
        }
    }

    @Test fun `o que entra no alto da lista de sessoes aparece`() {
        val r = comSessoes(pasta)
        cena(r, listOf(Tela.Sessoes), altura = 500) {
            aparece("O farol apagado")
            (r.aparelho as AparelhoFalso).internet.value = false
            aparece("Sem internet")
            onNodeWithText("Sem internet").assertIsDisplayed()
            onNode(hasScrollToIndexAction()).performScrollToIndex(5)
            r._importando.value = Importando("mesa.mp3", 0.3f)
            espera("o progresso da importação") { onAllNodesWithText("Importando mesa.mp3").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Importando mesa.mp3").assertIsDisplayed()
        }
    }

    @Test fun `ouve amostra, renomeia e junta pessoas`() {
        val r = comSessoes(pasta)
        cena(r, listOf(Tela.Sessoes, Tela.Sessao("s1"))) {
            aparece("A ponte cede")
            toca("Pessoas")
            botao("Ouvir amostra de Mestre")
            espera("tocando") { r.tocador.estado.value.tocando }
            onNodeWithContentDescription("Parar amostra").performClick()
            espera("parado") { !r.tocador.estado.value.tocando }
            onAllNodesWithText("Renomear")[1].performClick()
            aparece("Quem é Pessoa 2?")
            onNode(hasText("Nome") and hasSetTextAction()).performTextInput("Bia")
            toca("Salvar nome")
            aparece("Bia")
            onAllNodesWithText("Juntar com…").onFirst().performClick()
            aparece("Juntar Mestre com quem?")
            foto("juntar")
            onAllNodesWithText("Bia").let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
            aparece("Juntar Mestre com Bia?")
            toca("Manter separadas")
            assertEquals(5, r.acervo.transcricao("s1")!!.pessoas.size, "desistir não junta")
            onAllNodesWithText("Juntar com…").onFirst().performClick()
            aparece("Juntar Mestre com quem?")
            onAllNodesWithText("Bia").let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
            aparece("Juntar Mestre com Bia?")
            foto("juntar-confirma")
            toca("Juntar")
            espera("quatro pessoas") { r.acervo.transcricao("s1")!!.pessoas.size == 4 }
        }
        val t = r.acervo.transcricao("s1")!!
        assertEquals("Bia", t.rotulo(t.falas[0].pessoa), "as falas do Mestre passaram para a Bia")
    }

    @Test fun `cria campanha com varios nomes colados de uma vez e apaga`() {
        val r = Rolou(AparelhoFalso(pasta))
        cena(r, listOf(Tela.Campanhas)) {
            onAllNodesWithText("Criar campanha").onFirst().performClick()
            aparece("Nova campanha")
            onNode(hasText("Nome") and hasSetTextAction()).performTextInput("Mar Alto")
            toca("Salvar nome")
            aparece("Glossário")
            onNode(hasText("Nome") and hasSetTextAction()).performTextInput("Vaelindra, Thornhelm , vaelindra,")
            toca("Incluir")
            aparece("Thornhelm")
            assertEquals(listOf("Vaelindra", "Thornhelm"), r.acervo.campanhas.value.single().glossario)
            botao("Tirar Vaelindra")
            espera("nome tirado") { r.acervo.campanhas.value.single().glossario == listOf("Thornhelm") }
            botao("Apagar campanha")
            aparece("Apagar esta campanha?")
            onAllNodesWithText("Apagar campanha").onFirst().performClick()
            aparece("Nenhuma campanha ainda")
        }
    }

    @Test fun `apagar chave pede confirmacao`() {
        val r = Rolou(AparelhoFalso(pasta))
        r.chaves.cadastra(Provedor.OpenAI, "Pessoal", "sk-teste-0123456789abcdef4f2a")
        cena(r, listOf(Tela.Ajustes)) {
            botao("Apagar chave Pessoal, OpenAI")
            aparece("Apagar esta chave?")
            foto("apagar-chave")
            toca("Manter")
            assertEquals(1, r.chaves.lista.value.size, "desistir não apaga")
            botao("Apagar chave Pessoal, OpenAI")
            toca("Apagar chave")
            espera("nenhuma chave") { r.chaves.lista.value.isEmpty() }
        }
    }

    @Test fun `apagar a sessao tira tudo do disco`() {
        val r = comSessoes(pasta)
        val dela = r.acervo.pasta("s1")
        assertTrue(dela.exists())
        cena(r, listOf(Tela.Sessoes, Tela.Sessao("s1"))) {
            aparece("A ponte cede")
            botao("Mais opções")
            aparece("Trocar campanha")
            foto("mais-opcoes")
            toca("Apagar sessão")
            aparece("Apagar esta sessão?")
            toca("Manter")
            assertTrue(dela.exists(), "desistir não apaga")
            botao("Mais opções")
            aparece("Trocar campanha")
            toca("Apagar sessão")
            aparece("Não dá para desfazer")
            toca("Apagar sessão")
            espera("lista sem a sessão") { onAllNodesWithText("A travessia do poço").fetchSemanticsNodes().isEmpty() }
        }
        assertFalse(dela.exists())
        assertNull(r.acervo.pasta("x").parentFile.listFiles()!!.find { it.name.startsWith("s1") })
        assertTrue(r.acervo.pasta("s2").exists() && r.acervo.pasta("s3").exists(), "as outras ficam")
    }

    @Test fun `liga a LLM, cadastra a chave, resume, revisa e volta uma fala ao original`() {
        val segredo = "sk-teste-0123456789abcdef4f2a"
        var fora = true
        val s = Servidor { p ->
            when {
                segredo !in p.cabecalhos.getValue("authorization") -> 401 to ""
                p.caminho.endsWith("/models") -> 200 to "{}"
                fora -> 404 to ""
                "mudancas" in p.texto -> 200 to comoOpenAI("""{"mudancas":[{"fala":1,"texto":"Se a ponte caiu, a gente desce pelo Poço de Ormuã."},{"fala":2,"texto":"Não tem corda. [inaudível] e eu vou na frente."},{"fala":6,"texto":"Eu desço! Dezessete."}]}""")
                else -> 200 to comoOpenAI(RESUMO_DE_TESTE)
            }
        }
        val r = comSessoes(pasta) { s.endereco }
        s.use {
            cena(r, listOf(Tela.Sessoes, Tela.Sessao("s1"))) {
                aparece("A ponte cede")
                toca("Resumo")
                toca("Ligar o resumo narrativo")
                aparece("Falta a chave de API")
                toca("Cadastrar chave")
                aparece("Fica cifrada neste aparelho")
                onNodeWithText("Salvar chave").assertIsNotEnabled()
                val campo = hasText("Chave de API") and hasSetTextAction()
                onNode(campo).performTextInput("sk-outra-0123456789abcdef0000")
                toca("Salvar chave")
                aparece("O provedor recusou esta chave")
                assertEquals(emptyList(), r.chaves.lista.value)
                onNode(campo).performTextClearance()
                onNode(campo).performTextInput(segredo)
                toca("Salvar chave")
                aparece("com a chave Pessoal. Custo estimado: US$")
                assertTrue(s.pedidos.all { it.caminho.endsWith("/models") }, "nada do texto saiu antes de a pessoa mandar")

                toca("Enviar e resumir")
                aparece("O provedor não conhece o modelo gpt-6.2-sol.")
                fora = false
                toca("Continuar")
                aparece("A ponte cedeu e o grupo perdeu a passagem.")

                botao("Mais opções")
                aparece("Trocar campanha")
                toca("Revisar com LLM")
                aparece("Você vê cada mudança antes de aceitar")
                toca("Ligar a revisão")
                aparece("Enviar e revisar")
                toca("Enviar e revisar")
                // A segunda sugestão trocava "não vou" por "vou": o app nem mostra.
                aparece("sugeriu 2 mudanças")
                onAllNodesWithText("Usar esta mudança")[1].performClick()
                toca("Usar 1 mudança")
                aparece("Mudanças usadas. O original continua guardado.")
                toca("Transcrição")
                aparece("Se a ponte caiu, a gente desce pelo Poço de Ormuã.")
            }
            val t = r.acervo.transcricao("s1")!!
            assertEquals(FALAS.map { it.texto }.toMutableList().also { it[1] = "Se a ponte caiu, a gente desce pelo Poço de Ormuã." }, t.falas.map { it.texto })
            assertEquals(FALAS[1].texto, t.falas[1].original)
            assertFalse(java.io.File(r.acervo.pasta("s1"), "revisao.jsonl").exists())
            assertTrue(pasta.walk().filter { it.isFile }.none { segredo in it.readText(Charsets.ISO_8859_1) }, "a chave aberta foi para o disco")
            assertTrue(s.pedidos.none { "Mestre" in it.texto }, "nome dado na mesa saiu do aparelho")

            cena(r, listOf(Tela.Sessoes, Tela.Sessao("s1"))) {
                aparece("A ponte cede")
                botao("Fala revisada. Ver o texto original")
                aparece("Voltar ao original")
                toca("Voltar ao original")
                espera("texto original") { r.acervo.transcricao("s1")!!.falas == FALAS }
                toca("Resumo")
                aparece("A ponte cedeu e o grupo perdeu a passagem.")
            }
        }
    }

    @Test fun `resposta que volta antes de a tela ver o envio tambem aparece`() {
        val s = Servidor { 200 to comoOpenAI(RESUMO_DE_TESTE) }
        val r = comSessoes(pasta) { s.endereco }
        s.use {
            kotlinx.coroutines.runBlocking { assertNull(r.cadastra(Provedor.OpenAI, "Pessoal", "sk-teste-0123456789abcdef4f2a")) }
            r.ajusta { it.copy(ligadas = setOf(Funcao.Resumo)) }
            cena(r, listOf(Tela.Sessoes, Tela.Sessao("s1"))) {
                aparece("A ponte cede")
                toca("Resumo")
                aparece("Enviar e resumir")
                runOnUiThread {
                    r.envios.envia("s1", Funcao.Resumo, r.acervo.transcricao("s1")!!)
                    while (r.envios.atual.value != null) Thread.sleep(5)
                }
                aparece("A ponte cedeu e o grupo perdeu a passagem.")
            }
        }
    }

    @Test fun `no computador, o resumo sai de um modelo daqui, sem chave e sem internet`() {
        val s = Servidor(atende = ollama { "" })
        val r = comSessoes(pasta, temOllama = true) { s.endereco }
        (r.aparelho as AparelhoFalso).internet.value = false
        s.use {
            cena(r, listOf(Tela.Sessoes, Tela.Sessao("s1"))) {
                aparece("A ponte cede")
                toca("Resumo")
                toca("Ligar o resumo narrativo")
                aparece("Falta escolher quem faz")
                toca("Escolher provedor")
                aparece("Pelo Ollama, sem chave e sem custo.")
                onNodeWithText("Preço de entrada").assertDoesNotExist()
                toca("Usar")
                aparece("O modelo qwen4 faz tudo neste computador")
                toca("Resumir")
                aparece("ollama pull qwen4")
                s.atende = ollama("""{"name":"qwen3.5:latest"}""") { RESUMO_DE_TESTE }
                toca("Trocar provedor")
                onNode(hasText("Modelo") and hasSetTextAction()).performTextClearance()
                onNode(hasText("Modelo") and hasSetTextAction()).performTextInput("qwen3.5")
                toca("Usar")
                aparece("O modelo qwen3.5 faz tudo neste computador")
                onNodeWithText("ollama pull qwen4", substring = true).assertDoesNotExist()
                toca("Resumir")
                aparece("A ponte cedeu e o grupo perdeu a passagem.")
            }
            assertEquals(emptyList(), r.chaves.lista.value)
            assertFalse(java.io.File(pasta, "chaves.json").exists(), "o cofre de chaves não entra nesta história")
        }
    }

    @Test fun `por API, o audio so sai quando a pessoa manda`() {
        val s = Servidor { 200 to "{}" }
        val r = comSessoes(pasta) { s.endereco }
        s.use {
            kotlinx.coroutines.runBlocking { assertNull(r.cadastra(Provedor.OpenAI, "Pessoal", "sk-teste-0123456789abcdef4f2a")) }
            r.ajusta { it.copy(motor = Motor.Api) }
            cena(r, listOf(Tela.Sessoes, Tela.Sessao("s3"))) {
                aparece("O áudio vai para a OpenAI, com a chave Pessoal. São 1 min, 2 MB.")
                onNodeWithText("Enviar e transcrever").assertIsEnabled()
                (r.aparelho as AparelhoFalso).internet.value = false
                aparece("O envio espera a conexão voltar.")
                onNodeWithText("Enviar e transcrever").assertIsNotEnabled()
            }
            assertEquals(listOf("/v1/models"), s.pedidos.map { it.caminho })
        }
    }

    @Test fun `tocar na fala ouve dali, e durante a gravacao so avisa`() {
        val r = comSessoes(pasta)
        cena(r, listOf(Tela.Sessoes, Tela.Sessao("s1"))) {
            aparece("A ponte cede")
            espera("player pronto") { r.tocador.estado.value.sessao == "s1" }
            onNodeWithText("Se a ponte caiu", substring = true).performClick()
            espera("tocando a fala") { r.tocador.estado.value.let { it.tocando && it.posicao >= 12.0 } }
            foto("tocando")
            r.grava("", "Outra")
            espera("parou para gravar") { !r.tocador.estado.value.tocando }
            onNodeWithText("Se a ponte caiu", substring = true).performClick()
            aparece("Encerre a gravação atual para ouvir.")
            assertFalse(r.tocador.estado.value.tocando)
            r.encerraGravacao()
            espera("gravação encerrada") { r.gravacao.value == null }
        }
        assertEquals(Etapa.Parada, r.acervo.sessoes.value.first { it.nome == "Outra" }.etapa)
    }
}
