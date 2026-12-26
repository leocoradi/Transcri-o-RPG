package rolou.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import rolou.Andamento
import rolou.Importando
import rolou.dados.Ajustes
import rolou.dados.Etapa
import rolou.dados.Motor
import rolou.dados.json
import rolou.llm.Envio
import rolou.llm.Feita
import rolou.llm.Funcao
import rolou.llm.LOCAL
import rolou.llm.Provedor
import rolou.llm.Uso
import rolou.llm.objetoDe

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

    private fun SkikoComposeUiTest.espera(texto: String) = try {
        waitUntil(timeoutMillis = 20_000) { onAllNodesWithText(texto, substring = true).fetchSemanticsNodes().isNotEmpty() }
    } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
        foto("falhou")
        throw AssertionError("não apareceu: $texto (veja build/telas/falhou.png)", e)
    }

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

    /** Uma chave guardada e as duas funções de LLM ligadas. */
    private fun comLlm(motor: Motor = Motor.Preciso) = comSessoes(pasta).also { r ->
        val c = r.chaves.cadastra(Provedor.OpenAI, "Pessoal", "sk-teste-0123456789abcdef4f2a")
        r.ajusta { Ajustes(motor, setOf(Funcao.Resumo, Funcao.Revisao), Funcao.entries.associateWith { f -> Provedor.OpenAI.sugere(f)!!.let { Uso(c.id, it.modelo, it.entrada, it.saida) } }) }
    }

    private fun rolou.Rolou.devolve(f: Funcao, ate: Int, resposta: String) = java.io.File(acervo.pasta("s1"), "${f.name.lowercase()}.jsonl").writeText(json.encodeToString(Feita(ate, objetoDe(resposta))) + "\n")

    @Test fun `resumo narrativo, de desligado a pronto`() {
        val abre: suspend SkikoComposeUiTest.() -> Unit = { espera("A ponte cede"); onNodeWithText("Resumo").performClick(); espera("Resumo narrativo") }
        val s1 = arrayOf(Tela.Sessoes, Tela.Sessao("s1"))
        todas("resumo-sem-chave", comSessoes(pasta).also { it.ajusta { a -> a.copy(ligadas = setOf(Funcao.Resumo)) } }, *s1) { abre(); espera("Falta a chave") }
        val r = comLlm()
        todas("resumo-pedir", r, *s1) { abre(); espera("Custo estimado") }
        r.envios._atual.value = Envio("s1", Funcao.Resumo, 2, 3)
        todas("resumo-enviando", r, *s1) { abre(); espera("Resumindo parte 2 de 3") }
        r.envios._atual.value = null
        r.devolve(Funcao.Resumo, 4, RESUMO_DE_TESTE)
        r.envios._falhas.value = mapOf(("s1" to Funcao.Resumo) to "O provedor não respondeu.")
        todas("resumo-parou", r, *s1) { abre(); espera("Parou na parte 2 de 2") }
        (r.aparelho as AparelhoFalso).internet.value = false
        todas("resumo-sem-internet", r, *s1) { abre(); espera("Sem internet") }
        val daqui = comSessoes(java.io.File(pasta, "computador"), temOllama = true)
        daqui.ajusta { it.copy(ligadas = setOf(Funcao.Resumo)) }
        todas("resumo-sem-provedor", daqui, *s1) { abre(); espera("Falta escolher quem faz") }
        todas("provedor-local", daqui, *s1) { abre(); espera("Falta escolher quem faz"); onNodeWithText("Escolher provedor").performClick(); espera("Pelo Ollama") }
        daqui.ajusta { it.copy(usos = mapOf(Funcao.Resumo to Uso(LOCAL.id, "qwen4", 0.0))) }
        todas("resumo-local", daqui, *s1) { abre(); espera("faz tudo neste computador") }
        r.devolve(Funcao.Resumo, FALAS.lastIndex, RESUMO_DE_TESTE)
        todas("resumo-pronto", r, *s1) { abre(); espera("Quem apagou a lanterna") }
        todas("exportar-narrativo", r, *s1) { espera("A ponte cede"); onNodeWithContentDescription("Copiar ou exportar").performClick(); espera("Formato do arquivo"); espera("Resumo narrativo") }
    }

    @Test fun `revisao, do pedido as mudancas`() {
        val r = comLlm()
        val pilha = arrayOf(Tela.Sessoes, Tela.Sessao("s1"), Tela.Revisao("s1"))
        todas("revisao-pedir", r, *pilha) { espera("Custo estimado") }
        r.devolve(Funcao.Revisao, FALAS.lastIndex, """{"mudancas":[]}""")
        todas("revisao-nada", r, *pilha) { espera("Nada para mudar") }
        r.devolve(Funcao.Revisao, FALAS.lastIndex, """{"mudancas":[{"fala":1,"texto":"Se a ponte caiu, a gente desce pelo Poço de Ormuã!"},{"fala":3,"texto":"Eu tenho a corda que o Tadeu deu para a Ilka, no Farol."},{"fala":4,"texto":"Vinte metros. Já meio puída. Quem desce primeiro testa destreza?"}]}""")
        todas("revisao", r, *pilha) { espera("3 mudanças em nomes") }
        val revisada = r.acervo.transcricao("s1")!!
        r.acervo.salva("s1", revisada.copy(falas = revisada.falas.mapIndexed { i, f -> if (i == 1) f.copy(original = "se a ponte caiu a gente desce pelo poço de hormoan") else f }))
        todas("transcricao-revisada", r, Tela.Sessoes, Tela.Sessao("s1")) { espera("A ponte cede"); onNodeWithContentDescription("Fala revisada. Ver o texto original").performClick(); espera("hormoan") }
    }

    @Test fun `ajustes com LLM, API e chaves`() {
        val r = comLlm(Motor.Api)
        val ate: suspend SkikoComposeUiTest.(String) -> Unit = { texto -> onNode(hasScrollToNodeAction()).performScrollToNode(hasText(texto, substring = true)) }
        todas("ajustes-llm", r, Tela.Ajustes) { ate("As chaves ficam cifradas") }
        todas("chave", r, Tela.Ajustes) { ate("Cadastrar chave"); onNodeWithText("Cadastrar chave").performClick(); espera("Fica cifrada neste aparelho") }
        todas("chave-nvidia", r, Tela.Ajustes) {
            ate("Cadastrar chave"); onNodeWithText("Cadastrar chave").performClick(); espera("Fica cifrada neste aparelho")
            onAllNodesWithText("OpenAI").onLast().performClick(); espera("NVIDIA"); onNodeWithText("NVIDIA").performClick(); espera("O acesso grátis é para teste")
        }
        todas("provedor", r, Tela.Ajustes) { ate("Resumo narrativo"); onAllNodesWithText("Provedor e modelo")[1].performClick(); espera("Nome do modelo") }
        (r.aparelho as AparelhoFalso).cofre = false
        runCatching { r.chaves.conta(r.chaves.lista.value.single()) }
        todas("ajustes-cofre", r, Tela.Ajustes) { ate("Não deu para abrir o cofre") }
        todas("api-parada", r, Tela.Sessoes, Tela.Sessao("s3")) { espera("O áudio vai para a OpenAI") }
    }

    @Test fun `campanhas e ajustes`() {
        val r = comSessoes(pasta)
        todas("campanhas", r, Tela.Campanhas)
        todas("campanha", r, Tela.Campanhas, Tela.Campanha("c1")) { espera("Farol de Sarn") }
        todas("ajustes", r, Tela.Ajustes)
    }
}
