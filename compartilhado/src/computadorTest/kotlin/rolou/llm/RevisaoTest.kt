package rolou.llm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.jsonObject
import rolou.dados.Fala
import rolou.dados.Transcricao
import rolou.dados.json
import rolou.resumo.Nota

class RevisaoTest {
    private val glossario = listOf("Ormuã", "Ilka", "Tadeu", "Farol de Sarn", "Vaelindra", "Oskar Pé-de-Vento")
    private fun aceita(antes: String, depois: String) = assertEquals(depois, soNomesEPontuacao(antes, depois, glossario))
    private fun recusa(antes: String, depois: String, fica: String = antes) = assertEquals(fica, soNomesEPontuacao(antes, depois, glossario))

    @Test fun `aceita nome e pontuacao`() {
        aceita("desce pelo poço de Hormoan.", "desce pelo poço de Ormuã.")
        aceita("a corda que o Tadeo deu para a Elka", "a corda que o Tadeu deu para a Ilka")
        aceita("já meio puída quem desce primeiro", "Já meio puída. Quem desce primeiro?")
        aceita("o sino do farol de sarna", "o sino do Farol de Sarn")
        aceita("a vai lindra não ataca", "A Vaelindra não ataca.")
        aceita("chama o os cara pé de vento", "Chama o Oskar Pé-de-Vento.")
        aceita("fala com a Mirella e com a Mirela", "Fala com a Mirela e com a Mirela.")
        aceita("ele esta ai", "ele está aí")
    }

    @Test fun `recusa o que muda o sentido e guarda o resto`() {
        recusa("eu no vou na frente", "eu não vou na frente")
        recusa("eu não vou na frente", "eu vou na frente")
        recusa("a Vailindra não ataca", "a Vaelindra ataca")
        recusa("tirei 12 no dado", "tirei 17 no dado")
        recusa("tirei doze no dado", "tirei dezessete no dado")
        recusa("tem um [inaudível] na porta", "tem um guarda na porta")
        recusa("tem um guarda na porta", "tem um [inaudível] na porta")
        recusa("a porta abre", "a porta abre e o dragão aparece")
        recusa("a porta abre e o dragão aparece", "a porta abre")
        recusa("No vou.", "Não vou.")
        recusa("o rei morreu", "o Baltazar morreu")
        recusa("o Tadeo tirou 12 e no caiu", "O Tadeu tirou 17 e não caiu.", "O Tadeu tirou 12 e no caiu")
    }

    @Test fun `texto estranho nao quebra`() {
        for ((a, b) in listOf("" to "", "" to "oi", "oi" to "", "a  b" to "a b", "..." to "?", "a" to "a ".repeat(3000))) soNomesEPontuacao(a, b, glossario)
        assertEquals("oi", soNomesEPontuacao("oi", "", glossario))
    }

    @Test fun `a comparacao devolve as duas versoes inteiras`() {
        for ((a, b) in listOf("a b c d" to "a x c y z", "b c" to "a b c d", "" to "a", "a b" to "a b", "a a b a" to "a b a a")) {
            val t = compara(a, b)
            assertEquals(a, t.map { it.antes }.filter { it.isNotEmpty() }.joinToString(" "))
            assertEquals(b, t.map { it.depois }.filter { it.isNotEmpty() }.joinToString(" "))
        }
        assertEquals(listOf("pelo poço de" to "pelo poço de", "Hormoan." to "Ormuã."), compara("pelo poço de Hormoan.", "pelo poço de Ormuã.").map { it.antes to it.depois })
    }

    @Test fun `so chega na tela o que muda uma fala que existe, e o original fica guardado`() {
        val t = Transcricao(emptyList(), listOf(Fala(0.0, 1.0, "poço de Hormoan"), Fala(1.0, 2.0, null), Fala(2.0, 3.0, "tudo certo.", null, "tudo certo")))
        val r = json.parseToJsonElement("""{"mudancas":[{"fala":2,"texto":"Tudo certo."},{"fala":0,"texto":"poço de Ormuã"},{"fala":0,"texto":"poço de Ormuã!"},{"fala":1,"texto":"Oi"},{"fala":9,"texto":"x"},{"fala":-3,"texto":"x"}]}""").jsonObject
        val m = mudancas(listOf(Feita(2, r)), t, glossario)
        assertEquals(listOf(Nota(0, "poço de Ormuã"), Nota(2, "Tudo certo.")), m)
        val nova = t.comMudancas(m)
        assertEquals(listOf("poço de Ormuã", null, "Tudo certo."), nova.falas.map { it.texto })
        assertEquals(listOf("poço de Hormoan", null, "tudo certo"), nova.falas.map { it.original }, "o original é sempre o do transcritor")
        assertEquals(emptyList(), mudancas(listOf(Feita(2, r)), nova, glossario).filter { it.fala == 0 && it.texto == "poço de Ormuã" })
    }
}
