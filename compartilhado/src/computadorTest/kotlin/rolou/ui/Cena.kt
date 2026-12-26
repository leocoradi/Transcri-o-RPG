package rolou.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import java.io.File
import javax.crypto.spec.SecretKeySpec
import javax.imageio.ImageIO
import kotlin.math.sin
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import rolou.Aparelho
import rolou.Rolou
import rolou.Telas
import rolou.Trabalho
import rolou.audio.Bateria
import rolou.audio.GravaBlocos
import rolou.audio.Microfone
import rolou.audio.Saida
import rolou.audio.TAXA
import rolou.dados.Campanha
import rolou.dados.Etapa
import rolou.dados.Fala
import rolou.dados.Pessoa
import rolou.dados.Sessao
import rolou.dados.Transcricao
import rolou.llm.Provedor
import rolou.tema.TemaRolou

/**
 * Aparelho de mentira. O microfone entrega 65 s de uma vez e depois se cala, para a tela sossegar e o teste seguir; o
 * alto-falante engole o som no tempo certo.
 */
class AparelhoFalso(override val pasta: File, override val temOllama: Boolean = false) : Aparelho {
    @Volatile var carga: Int? = 82
    override val bateria = Bateria { carga }
    override val internet = MutableStateFlow(true)
    override val fios = 1
    override fun microfone() = object : Microfone {
        var n = 0
        override fun le(destino: ShortArray): Int {
            if (n >= 65 * TAXA) { Thread.sleep(20); return 0 }
            for (i in destino.indices) destino[i] = tom(n++)
            return destino.size
        }
        override fun close() = Unit
    }
    override fun saida() = object : Saida { override fun escreve(som: ShortArray) = Thread.sleep(som.size * 1000L / TAXA); override fun close() = Unit }
    override fun trabalho(t: Trabalho?) = Unit
    override fun alerta(titulo: String, texto: String) = Unit
    @Volatile var cofre = true
    override fun chaveMestra(cria: Boolean) = if (cofre) SecretKeySpec(ByteArray(32) { it.toByte() }, "AES") else error("cofre fechado")
}

private fun tom(i: Int) = (sin(i * 0.11) * 14_000 * (0.15 + 0.85 * sin(i / 9000.0) * sin(i / 9000.0)) * (0.3 + 0.7 * sin(i / 31000.0) * sin(i / 31000.0))).toInt().toShort()

val FALAS = listOf(
    Fala(4.0, 11.0, "A ponte cede. Do outro lado, alguém apaga a lanterna.", 1),
    Fala(12.0, 16.0, "Se a ponte caiu, a gente desce pelo poço de Ormuã.", 2),
    Fala(17.0, 21.0, "Não tem corda. [inaudível] e eu não vou na frente.", 4),
    Fala(24.0, 31.0, "Eu tenho a corda que o Tadeu deu para a Ilka no farol.", 3),
    Fala(33.0, 40.0, "Vinte metros, já meio puída. Quem desce primeiro testa destreza.", 1),
    Fala(42.0, 44.0, "Alguém quer mais refrigerante antes de rolar?", 5),
    Fala(45.0, 47.0, "Eu desço. Dezessete.", 2),
    Fala(48.0, 50.0, null, null),
    Fala(52.0, 60.0, "Você chega ao fundo do poço e ouve o sino do Farol de Sarn.", 1),
)

/** O que a LLM devolveria para [FALAS]. */
const val RESUMO_DE_TESTE = """{
"acontecimentos":[{"fala":0,"texto":"A ponte cedeu e o grupo perdeu a passagem."},{"fala":6,"texto":"A Pessoa 2 desceu pelo poço de Ormuã com a corda de Tadeu."}],
"npcs":[{"fala":3,"nome":"Tadeu","texto":"Deu a corda para a Ilka no farol."}],
"lugares_e_itens":[{"fala":1,"nome":"Poço de Ormuã","texto":"Passagem para o outro lado da ponte."},{"fala":4,"nome":"Corda","texto":"Vinte metros, já meio puída."}],
"decisoes":[{"fala":1,"texto":"Descer pelo poço."}],
"pontas_soltas":[{"fala":0,"texto":"Quem apagou a lanterna do outro lado?"}],
"fora_do_jogo":[{"fala":5,"texto":"Conversa sobre refrigerante."}]}"""

/** Três sessões e uma campanha, como no protótipo. */
fun comSessoes(pasta: File, temOllama: Boolean = false, endereco: (Provedor) -> String = { "http://127.0.0.1:9/v1" }): Rolou {
    val r = Rolou(AparelhoFalso(pasta, temOllama), endereco)
    val c = Campanha("c1", "Costa de Ormuã", listOf("Ormuã", "Ilka", "Tadeu", "Farol de Sarn", "Ordem do Sal"))
    r.acervo.salva(c)
    val dia = 86_400_000L
    val base = 1_765_540_800_000L
    for ((id, nome, quando) in listOf(Triple("s1", "A travessia do poço", base), Triple("s2", "O farol apagado", base + 7 * dia), Triple("s3", "Sessão de 5 de dezembro", base - 7 * dia))) {
        GravaBlocos(r.acervo.pastaSom(id)).use { it.escreve(ShortArray(TAXA * 70) { i -> tom(i) }) }
        r.acervo.salva(Sessao(id, if (id == "s3") "" else "c1", nome, quando, 70.0, Etapa.Parada))
    }
    r.acervo.salva("s1", Transcricao(listOf(Pessoa(1, "Mestre")) + (2..5).map { Pessoa(it) }, FALAS))
    r.acervo.muda("s1") { it.copy(etapa = Etapa.Pronta, pessoas = 5, marcas = listOf(15.0, 58.0)) }
    return r
}

/**
 * Abre o app inteiro em uma tela e confere o que vale para todas: alvo de toque de 48 dp, nome para o leitor de tela em
 * tudo que se toca, e nenhum texto cortado. A imagem fica em build/telas para olhar.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
fun cena(rolou: Rolou, pilha: List<Tela>, largura: Int = 412, altura: Int = 915, escuro: Boolean = false, fonte: Float = 1f, usa: suspend SkikoComposeUiTest.(Navegacao) -> Unit) {
    val nav = Navegacao(pilha)
    SkikoComposeUiTest(largura * 2, altura * 2, density = Density(2f, fonte)).runTest {
        setContent { TemaRolou(escuro) { Surface(color = MaterialTheme.colorScheme.background) { Telas(rolou, nav) } } }
        usa(nav)
    }
}

@OptIn(ExperimentalTestApi::class)
fun SkikoComposeUiTest.foto(nome: String) {
    waitForIdle()
    val arquivo = File("build/telas/$nome.png").also { it.parentFile.mkdirs() }
    ImageIO.write(captureToImage().toAwtImage(), "png", arquivo)
    val problemas = mutableListOf<String>()
    for (n in onAllNodes(hasClickAction()).fetchSemanticsNodes()) {
        val dito = n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + listOfNotNull(n.config.getOrNull(SemanticsProperties.EditableText)?.text)
        if (dito.all { it.isBlank() }) problemas += "sem nome para o leitor de tela: ${n.boundsInRoot}"
        val (l, a) = n.size.width / 2f to n.size.height / 2f
        if (l < 47.5 || a < 47.5) problemas += "alvo de $l x $a dp: $dito"
    }
    for (n in onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()) {
        val medido = mutableListOf<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull() ?: continue
        if (medido.didOverflowHeight || (0 until medido.lineCount).any(medido::isLineEllipsized)) problemas += "texto cortado: ${medido.layoutInput.text}"
    }
    assertTrue(problemas.isEmpty(), "$nome\n" + problemas.joinToString("\n"))
}
