package rolou.resumo

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import rolou.dados.Pessoa
import rolou.dados.Transcricao
import rolou.dados.json
import rolou.exporta.Documento
import rolou.exporta.partes
import rolou.exporta.txt
import rolou.llm.Feita
import rolou.ui.FALAS

class NarrativoTest {
    private fun feita(ate: Int, vararg campos: Pair<String, String>) =
        Feita(ate, JsonObject(Assunto.entries.associate { a -> a.campo to (campos.toMap()[a.campo]?.let { json.parseToJsonElement(it) } ?: JsonArray(emptyList())) }))

    @Test fun `junta as partes na ordem e descarta o que nao da para conferir`() {
        val n = narrativo(listOf(
            feita(10,
                "acontecimentos" to """[{"fala":9,"texto":"b"},{"fala":2,"texto":"a"},{"fala":11,"texto":"fala que não foi enviada"},{"fala":-1,"texto":"x"},{"fala":3,"texto":"  "}]""",
                "npcs" to """[{"fala":4,"nome":"Tadeu","texto":"Deu a corda."},{"fala":5,"nome":"Ilka","texto":"Faroleira."},{"fala":5,"nome":" ","texto":"sem nome"}]""",
                "pontas_soltas" to """[{"fala":1,"texto":"Quem apagou a lanterna?"},{"fala":6,"texto":"De quem é a corda?"}]"""),
            feita(20,
                "acontecimentos" to """[{"fala":12,"texto":"c"},{"fala":2,"texto":"a de novo"}]""",
                "npcs" to """[{"fala":15,"nome":"tadeu","texto":"Faroleiro que deu a corda e mentiu."},{"fala":16,"nome":"Sarn","texto":"Capitão."}]""",
                "pontas_soltas" to """[{"fala":1,"texto":"Quem apagou a lanterna?"}]"""),
        ))
        assertEquals(listOf("a", "b", "c"), n.getValue(Assunto.Acontecimentos).map { it.texto })
        assertEquals(
            listOf(Nota(4, "Faroleiro que deu a corda e mentiu.", "tadeu"), Nota(5, "Faroleira.", "Ilka"), Nota(16, "Capitão.", "Sarn")),
            n.getValue(Assunto.Npcs), "quem ganhou informação fica no lugar em que apareceu primeiro",
        )
        assertEquals(listOf("Quem apagou a lanterna?"), n.getValue(Assunto.Pontas).map { it.texto }, "a corda foi resolvida na segunda parte")
        assertEquals(emptyList(), n.getValue(Assunto.Decisoes))
    }

    @Test fun `o que ja se sabe encolhe quando nao cabe, sem esquecer quem e citado nem as pontas`() {
        val n = mapOf(
            Assunto.Acontecimentos to List(9) { Nota(it, "acontecimento $it") },
            Assunto.Npcs to listOf(Nota(1, "Deu a corda.", "Tadeu"), Nota(2, "Faroleira.", "Ilka"), Nota(3, "Ladrão.", "Bo")),
            Assunto.LugaresEItens to listOf(Nota(4, "Tem um sino.", "Farol de Sarn")),
            Assunto.Pontas to listOf(Nota(5, "Quem apagou a lanterna?")),
        )
        val inteiro = jaSabido(n, "", 10_000)
        for (x in listOf("acontecimento 0", "Tadeu", "Ilka", "Farol", "Bo\"", "lanterna")) assertContains(inteiro, x)
        val curto = jaSabido(n, "7 Pessoa 1: O faról, e a ILKA?", 100)
        for (x in listOf("acontecimento 8", "Ilka", "Farol", "lanterna")) assertContains(curto, x)
        for (x in listOf("acontecimento 0", "Tadeu", "Bo\"")) assertFalse(x in curto, x)
    }

    @Test fun `campo faltando ou de outro tipo nao derruba o resumo`() {
        val r = json.parseToJsonElement("""{"acontecimentos":[{"fala":"2","texto":"a"},{"texto":"sem fala"},7],"npcs":"nenhum","outro":1}""").jsonObject
        assertEquals(listOf("a"), narrativo(listOf(Feita(5, r))).getValue(Assunto.Acontecimentos).map { it.texto })
        assertEquals(emptyMap(), narrativo(emptyList()))
    }

    @Test fun `o nome dado na mesa entra so na hora de mostrar`() {
        val t = Transcricao(listOf(Pessoa(1, "Mestre"), Pessoa(2), Pessoa(12, "Bia")), FALAS)
        assertEquals("Mestre viu Bia e Pessoa 2, mas não a Pessoa 7.", Nota(0, "Pessoa 1 viu Pessoa 12 e Pessoa 2, mas não a Pessoa 7.").dita(t))
        assertEquals("Tadeu: deu a corda para Bia.", Nota(0, "deu a corda para Pessoa 12.", "Tadeu").dita(t))
        assertEquals("Bia viu Bia.", Nota(0, "Pessoa 2 viu Pessoa 12.").dita(t.junta(12, 2)), "resumo feito antes de juntar")
    }

    @Test fun `entra no arquivo exportado com o tempo da fala`() {
        val t = Transcricao(listOf(Pessoa(1, "Mestre")), FALAS)
        val n = narrativo(listOf(feita(8, "acontecimentos" to """[{"fala":2,"texto":"Faltou corda para a Pessoa 1."}]""")))
        assertEquals("S\nd\n\nRESUMO NARRATIVO\n\n\nAcontecimentos\n\n- [0:00:17] Faltou corda para a Mestre.\n", Documento("S", "d", partes(n, t)).txt())
    }
}
