package rolou.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import rolou.Andamento
import rolou.Importando
import rolou.dados.Etapa

/** Cada tela em cada estado, no celular claro e escuro, com a letra no dobro do tamanho e no computador. */
@OptIn(ExperimentalTestApi::class)
class TelasTest {
    private val pasta = createTempDirectory("rolou").toFile()
    @AfterTest fun limpa() { pasta.deleteRecursively() }

    private fun todas(nome: String, rolou: rolou.Rolou, vararg pilha: Tela, faz: suspend SkikoComposeUiTest.() -> Unit = {}) {
        cena(rolou, pilha.toList()) { faz(); foto(nome) }
        cena(rolou, pilha.toList(), escuro = true) { faz(); foto("$nome-escuro") }
        cena(rolou, pilha.toList(), fonte = 2f) { faz(); foto("$nome-letra-grande") }
        cena(rolou, pilha.toList(), largura = 1200, altura = 760) { faz(); foto("$nome-computador") }
    }

    private fun SkikoComposeUiTest.espera(texto: String) = waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(texto, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test fun `lista vazia`() = todas("sessoes-vazia", rolou.Rolou(AparelhoFalso(pasta)), Tela.Sessoes)

    @Test fun `lista com sessoes, uma transcrevendo e uma importacao`() {
        val r = comSessoes(pasta)
        r.acervo.muda("s2") { it.copy(etapa = Etapa.Transcrevendo, transcrito = 30.0) }
        r._andamento.value = Andamento("s2", Etapa.Transcrevendo, 30.0, 70.0, 95.0)
        r._importando.value = Importando("mesa de sexta", 0.3f)
        todas("sessoes", r, Tela.Sessoes)
    }

    @Test fun `nova gravacao`() = todas("nova", comSessoes(pasta), Tela.Sessoes, Tela.Nova) { espera("Cabem cerca de") }

    @Test fun `sessao pronta`() {
        val r = comSessoes(pasta)
        todas("transcricao", r, Tela.Sessoes, Tela.Sessao("s1")) { espera("A ponte cede") }
        todas("pessoas", r, Tela.Sessoes, Tela.Sessao("s1")) { espera("A ponte cede"); onNodeWithText("Pessoas").performClick(); espera("Ouça a amostra") }
        todas("resumo", r, Tela.Sessoes, Tela.Sessao("s1")) { espera("A ponte cede"); onNodeWithText("Resumo").performClick(); espera("Feito no aparelho") }
        todas("exportar", r, Tela.Sessoes, Tela.Sessao("s1")) { espera("A ponte cede"); onNodeWithContentDescription("Copiar ou exportar").performClick(); espera("Formato do arquivo") }
    }

    @Test fun `sessao sem transcricao, parada e andando`() {
        val r = comSessoes(pasta)
        todas("so-audio", r, Tela.Sessoes, Tela.Sessao("s3")) { espera("Ainda sem transcrição") }
        r.acervo.muda("s2") { it.copy(transcrito = 30.0, aviso = "A conexão caiu. O que já foi feito está salvo.") }
        todas("parada", r, Tela.Sessoes, Tela.Sessao("s2")) { espera("parou em") }
        r.acervo.muda("s2") { it.copy(etapa = Etapa.Transcrevendo, transcrito = 30.0) }
        r._andamento.value = Andamento("s2", Etapa.Transcrevendo, 30.0, 70.0, 95.0)
        todas("processando", r, Tela.Sessoes, Tela.Sessao("s2")) { espera("Faltam cerca de") }
    }

    @Test fun `campanhas e ajustes`() {
        val r = comSessoes(pasta)
        todas("campanhas", r, Tela.Campanhas)
        todas("campanha", r, Tela.Campanhas, Tela.Campanha("c1")) { espera("Farol de Sarn") }
        todas("ajustes", r, Tela.Ajustes)
    }
}
