package rolou.fala

import java.io.File
import kotlinx.serialization.Serializable
import rolou.audio.Som
import rolou.audio.TAXA
import rolou.dados.Diario
import rolou.dados.Fala
import rolou.dados.Pessoa
import rolou.dados.Transcricao
import rolou.dados.json

private const val BLOCO_VOZES = 300 * TAXA

@Serializable private class LinhaTexto(val trechos: List<Trecho>, val proxima: Long)

/** Som em texto com autoria. Cada janela e cada bloco de vozes fica salvo: ao recomeçar, continua do próximo. */
class Processador(private val pasta: File, private val som: Som) {
    private val texto = Diario(File(pasta, "texto.jsonl"))
    private val vozes = Diario(File(pasta, "vozes.jsonl"))

    private fun feito() = texto.linhas().lastOrNull()?.let { json.decodeFromString<LinhaTexto>(it).proxima } ?: 0L
    val textoPronto get() = feito() >= som.amostras

    /** [andou] recebe até que segundo a transcrição chegou. */
    fun transcreve(transcritor: Transcritor, segue: () -> Boolean, andou: (Double) -> Unit) {
        var pos = feito()
        while (pos < som.amostras && segue()) {
            andou(pos.toDouble() / TAXA)
            val j = transcritor.janela(pos)
            texto.anota(json.encodeToString(LinhaTexto(j.trechos, j.proxima)))
            pos = j.proxima
        }
        andou(pos.toDouble() / TAXA)
    }

    fun separaVozes(separa: SeparaVozes, segue: () -> Boolean, andou: (Double) -> Unit) {
        var bloco = vozes.linhas().size
        while (bloco * BLOCO_VOZES.toLong() < som.amostras && segue()) {
            val ini = bloco * BLOCO_VOZES.toLong()
            andou(ini.toDouble() / TAXA)
            vozes.anota(json.encodeToString(separa.ouve(som.leFloat(ini, BLOCO_VOZES), ini.toDouble() / TAXA)))
            bloco++
        }
    }

    fun monta(glossario: List<String>): Transcricao = montaTranscricao(
        texto.linhas().flatMap { json.decodeFromString<LinhaTexto>(it).trechos },
        juntaVozes(vozes.linhas().flatMap { json.decodeFromString<List<VozLocal>>(it) }),
        glossario,
    )

    /** As assinaturas de voz identificam pessoas; depois de numerar, não há motivo para guardar. */
    fun limpa() { texto.apaga(); vozes.apaga() }
}

internal fun montaTranscricao(trechos: List<Trecho>, turnos: List<Turno>, glossario: List<String>): Transcricao {
    val comuns = comuns(trechos.mapNotNull { it.texto })
    val falas = trechos.sortedBy { it.ini }.map { t ->
        Fala(t.ini, t.fim, t.texto?.let { corrigeNomes(it, glossario, comuns) }, quemFalou(t.ini, t.fim, turnos))
    }.fold(mutableListOf<Fala>()) { juntas, f ->
        // [inaudível] atrás de [inaudível], da mesma pessoa, é um só: um laço do modelo chega a render vinte seguidos.
        val antes = juntas.lastOrNull()
        if (antes != null && antes.texto == null && f.texto == null && antes.pessoa == f.pessoa && f.ini - antes.fim < 1) juntas[juntas.lastIndex] = antes.copy(fim = maxOf(antes.fim, f.fim))
        else juntas += f
        juntas
    }
    // Só quem ficou com alguma fala entra, renumerado por ordem de aparição.
    val ordem = falas.mapNotNull { it.pessoa }.distinct().withIndex().associate { (i, p) -> p to i + 1 }
    return Transcricao(ordem.values.map { Pessoa(it) }, falas.map { it.copy(pessoa = ordem[it.pessoa]) })
}
