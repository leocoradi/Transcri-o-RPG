package rolou.llm

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import rolou.dados.Diario
import rolou.dados.Transcricao
import rolou.dados.json
import rolou.fala.INAUDIVEL
import rolou.rede.RespostaRuim
import rolou.rede.insiste
import rolou.resumo.ESQUEMA_DO_RESUMO
import rolou.resumo.INSTRUCAO_DO_RESUMO
import rolou.resumo.jaSabido
import rolou.resumo.narrativo

/**
 * O que pode usar um provedor. Uma hora de fala sem parar tem cerca de 70 mil letras: [porParte] é quantas vão de cada
 * vez, porque com texto demais a LLM pula acontecimentos. [saida] é o tamanho estimado da resposta em relação ao texto.
 */
enum class Funcao(internal val instrucao: String, internal val esquema: JsonObject, internal val porParte: Int, internal val saida: Double) {
    Audio("", JsonObject(emptyMap()), 0, 0.0),
    Resumo(INSTRUCAO_DO_RESUMO, ESQUEMA_DO_RESUMO, 60_000, 0.35),
    // A resposta repete as falas que mudaram, então a parte é menor para ela caber inteira.
    Revisao(INSTRUCAO_DA_REVISAO, ESQUEMA_DA_REVISAO, 30_000, 0.6),
}

/** Para uma função: qual chave, qual modelo e quanto ele custa, em dólar por milhão de tokens ou por hora de áudio. */
@Serializable
data class Uso(val chave: String, val modelo: String, val entrada: Double, val saida: Double = 0.0)

/** Uma parte já respondida: até qual fala ela foi e o que a LLM devolveu. */
@Serializable
class Feita(val ate: Int, val resposta: JsonObject)

private const val MENOR_PARTE = 6_000
// Medido com transcrições em português: de 3,2 a 4,3 letras por token. O número baixo faz a estimativa errar para mais.
private const val LETRAS_POR_TOKEN = 3.5
/** O que a LLM costuma pensar antes de responder também é cobrado como saída. */
private const val TOKENS_PENSANDO = 2_000

/** As falas como a LLM as lê. Quem tem nome vai como Pessoa 1, Pessoa 2: os nomes dados na mesa ficam no aparelho. */
private fun linhas(t: Transcricao) = t.falas.mapIndexed { i, f -> "$i ${f.pessoa?.let { "Pessoa $it" } ?: "Alguém"}: ${f.texto ?: INAUDIVEL}" }

/** O índice da última linha de cada parte, com partes de tamanho parecido e de até [limite] letras. */
internal fun corta(linhas: List<String>, de: Int, limite: Int): List<Int> {
    val total = (de..linhas.lastIndex).sumOf { linhas[it].length + 1 }
    val partes = (total + limite - 1) / limite
    var soma = 0
    return buildList { for (i in de..linhas.lastIndex) { soma += linhas[i].length + 1; if (soma.toLong() * partes >= total.toLong() * (size + 1)) add(i) } }
}

/** O pedido de uma função sobre uma transcrição. O diário guarda cada resposta antes do envio seguinte: se parar, continua dali. */
internal class EmPartes(private val funcao: Funcao, private val diario: Diario, private val t: Transcricao, private val glossario: List<String>, private val porParte: Int = funcao.porParte) {
    private val linhas = linhas(t)

    // Diário estragado recomeça do zero: as partes só valem em sequência.
    fun feitas(): List<Feita> = try { diario.linhas().map { json.decodeFromString<Feita>(it) } } catch (e: SerializationException) { apaga(); emptyList() }
    private fun proxima(feitas: List<Feita>) = (feitas.lastOrNull()?.ate ?: -1) + 1

    /** Quantas partes faltam, na divisão normal. */
    fun faltam() = corta(linhas, proxima(feitas()), porParte).size

    /** Quanto deve custar, em dólar, enviar o que falta. */
    fun custo(u: Uso): Double {
        val feitas = feitas()
        val fala = linhas.drop(proxima(feitas)).sumOf { it.length + 1 }
        // O que acompanha cada parte: as instruções, o formato da resposta e o que já se sabe das anteriores.
        val junto = faltam() * (funcao.instrucao.length + funcao.esquema.toString().length + glossario.sumOf { it.length + 2 } + 3_000)
        return ((fala + junto) / LETRAS_POR_TOKEN * u.entrada + (fala * funcao.saida / LETRAS_POR_TOKEN + faltam() * TOKENS_PENSANDO) * u.saida) / 1e6
    }

    /** Anda até o fim, ou até [segue] negar. [andou] recebe a parte que vai agora e o total. */
    fun envia(conta: Conta, modelo: String, segue: () -> Boolean, espera: Long = 1000, andou: (Int, Int) -> Unit) {
        var limite = porParte
        var saida = SAIDA_MAXIMA
        while (segue()) {
            val feitas = feitas()
            val de = proxima(feitas)
            val cortes = corta(linhas, de, limite)
            val ate = cortes.firstOrNull() ?: return
            andou(feitas.size + 1, feitas.size + cortes.size)
            val falas = linhas.subList(de, ate + 1).joinToString("\n")
            try {
                val r = insiste(3, espera, segue) { conta.pergunta(modelo, funcao.instrucao, texto(feitas, falas, limite), funcao.esquema, saida) }
                diario.anota(json.encodeToString(Feita(ate, r)))
            } catch (e: Exception) {
                // No computador a parte é largada no meio, porque não custou nada.
                if (!segue() && conta.provedor == Provedor.Local) return
                // Texto grande demais para o modelo ou resposta cortada: uma parte menor costuma passar.
                val cabeMenos = e is RespostaInutil || e is RespostaRuim && e.codigo in listOf(400, 413)
                if (!cabeMenos || falas.length <= MENOR_PARTE) throw e
                val passouDoPlano = e is RespostaRuim && e.codigo == 413
                // O 413 não é cobrado, então dá para descer aos poucos: partes maiores gastam menos pedidos do plano gratuito.
                limite = if (passouDoPlano) falas.length * 2 / 3 else falas.length / 2
                // Há plano que soma o espaço reservado para a resposta ao limite de tokens por minuto.
                if (passouDoPlano) saida = maxOf(saida / 2, 4_000)
            }
        }
    }

    private fun texto(feitas: List<Feita>, falas: String, limite: Int) = listOfNotNull(
        glossario.takeIf { it.isNotEmpty() }?.joinToString(", ", "Glossário da campanha: ", "."),
        if (funcao == Funcao.Resumo && feitas.isNotEmpty()) jaSabido(narrativo(feitas), falas, limite / 4) else null,
        "Falas:\n$falas",
    ).joinToString("\n\n")

    fun apaga() = diario.apaga()
}
