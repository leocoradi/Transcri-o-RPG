package rolou.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import rolou.Rolou
import rolou.dados.Etapa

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
