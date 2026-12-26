package rolou.dados

import java.util.UUID
import kotlinx.serialization.Serializable

@Serializable
data class Campanha(val id: String = UUID.randomUUID().toString(), val nome: String, val glossario: List<String> = emptyList())

/** Parada: o áudio está salvo e a transcrição espera a pessoa pedir, porque nunca começou ou porque foi interrompida. */
enum class Etapa { Gravando, Parada, Fila, Baixando, Transcrevendo, Vozes, Pronta }

@Serializable
data class Sessao(
    val id: String = UUID.randomUUID().toString(),
    val campanha: String,
    val nome: String,
    /** Milissegundos desde 1970, em UTC; a tela mostra no fuso do aparelho. */
    val inicio: Long,
    val segundos: Double = 0.0,
    val etapa: Etapa = Etapa.Gravando,
    /** Segundos marcados durante a gravação ou a escuta. */
    val marcas: List<Double> = emptyList(),
    /** Até onde a transcrição já foi, em segundos. */
    val transcrito: Double = 0.0,
    /** Quantas pessoas a separação das vozes achou. */
    val pessoas: Int = 0,
    /** O que interrompeu a gravação ou a transcrição, já em português para a tela. */
    val aviso: String? = null,
) {
    val processando get() = etapa in listOf(Etapa.Fila, Etapa.Baixando, Etapa.Transcrevendo, Etapa.Vozes)
}

@Serializable
data class Pessoa(val id: Int, val nome: String? = null) { val rotulo get() = nome ?: "Pessoa $id" }

/** Texto null é [inaudível]. [original] guarda o que o transcritor escreveu antes de uma revisão aceita. */
@Serializable
data class Fala(val ini: Double, val fim: Double, val texto: String?, val pessoa: Int? = null, val original: String? = null)

/** [viraram] diz quem ficou com as falas de um número que saiu da lista: um resumo já feito ainda cita o número antigo. */
@Serializable
data class Transcricao(val pessoas: List<Pessoa> = emptyList(), val falas: List<Fala> = emptyList(), val viraram: Map<Int, Int> = emptyMap()) {
    fun rotulo(pessoa: Int?) = pessoas.find { it.id == pessoa }?.rotulo ?: "Voz não identificada"

    /** O número de uma pessoa nova. Número já usado não volta. */
    val proxima get() = ((pessoas.map { it.id } + viraram.keys).maxOrNull() ?: 0) + 1

    private fun Map<Int, Int>.vira(some: Int, fica: Int) = mapValues { if (it.value == some) fica else it.value } + (some to fica)

    fun renomeia(pessoa: Int, nome: String) =
        copy(pessoas = pessoas.map { if (it.id == pessoa) it.copy(nome = nome.trim().ifEmpty { null }) else it })

    /** Tudo que era de [some] passa para [fica]. */
    fun junta(fica: Int, some: Int): Transcricao {
        if (fica == some) return this
        val nome = pessoas.find { it.id == fica }?.nome ?: pessoas.find { it.id == some }?.nome
        return copy(
            pessoas = pessoas.filter { it.id != some }.map { if (it.id == fica) it.copy(nome = nome) else it },
            falas = falas.map { if (it.pessoa == some) it.copy(pessoa = fica) else it },
            viraram = viraram.vira(some, fica),
        )
    }

    /** Uma [pessoa] que ainda não existe entra na lista, e quem ficou sem nenhuma fala sai. */
    fun corrigeAutor(indice: Int, pessoa: Int): Transcricao {
        val novas = falas.mapIndexed { i, f -> if (i == indice) f.copy(pessoa = pessoa) else f }
        val com = novas.mapNotNull { it.pessoa }.toSet()
        val (ficam, somem) = (pessoas + listOf(Pessoa(pessoa)).filter { n -> pessoas.none { it.id == n.id } }).partition { it.id in com }
        return Transcricao(ficam, novas, somem.fold(viraram) { v, p -> v.vira(p.id, pessoa) })
    }

    /** A fala que estava no ar, ou tinha acabado de acontecer, em um ponto do áudio. */
    fun falaEm(segundos: Double) = falas.indexOfLast { it.ini <= segundos }

    fun segundosPorPessoa(): Map<Int?, Double> = falas.groupBy { it.pessoa }.mapValues { (_, f) -> f.sumOf { it.fim - it.ini } }

    /** O trecho em que a pessoa mais falou sem parar, até 10 s, para reconhecer a voz. Fica com menos de 5 s só se ela nunca falou tudo isso. */
    fun amostra(pessoa: Int): ClosedFloatingPointRange<Double>? {
        var melhor: ClosedFloatingPointRange<Double>? = null
        var ini = 0.0
        var fim = -1.0
        for (f in falas) {
            if (f.pessoa != pessoa) { fim = -1.0; continue }
            if (fim < 0 || f.ini - fim > 0.6) ini = f.ini
            fim = f.fim
            if (melhor == null || fim - ini > melhor.endInclusive - melhor.start) melhor = ini..fim
        }
        return melhor?.let { it.start..minOf(it.endInclusive, it.start + 10) }
    }
}
