package rolou.audio

import java.io.Closeable
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** O microfone não abriu ou parou de responder. */
class SemMicrofone(motivo: String) : IOException(motivo)

/** Entrada de som. [le] espera ter som e devolve quantas amostras vieram; abrir e ler lançam [SemMicrofone]. */
interface Microfone : Closeable {
    fun le(destino: ShortArray): Int

    /** O sistema cala o microfone (ligação, outro app, bloqueio nos atalhos do Android) e só chega silêncio. */
    val tomado: Boolean get() = false
}

/** Carga de 0 a 100, ou null quando o aparelho não tem bateria ou está na tomada. */
fun interface Bateria { fun carga(): Int? }

enum class Aviso { BateriaBaixa, BateriaNoFim, PoucoEspaco, MicrofoneTomado, MicrofoneMudo, MicrofoneCaiu }
enum class Parada { Pedida, DiscoCheio, SemMicrofone }

data class Gravando(
    val segundos: Double = 0.0,
    val nivel: Float = 0f,
    val blocos: Int = 0,
    val pausado: Boolean = false,
    val avisos: Set<Aviso> = emptySet(),
    val parada: Parada? = null,
)

/** Reserva para fechar a gravação e salvar a sessão mesmo com o disco no fim. */
private const val RESERVA = 50L * 1024 * 1024
private const val MEIA_HORA = 1800 * BYTES_POR_SEGUNDO
private const val TENTATIVAS_NO_COMECO = 3
/** Microfone ligado sempre traz algum ruído: pico de até 4 em 32.768 por 10 s é microfone desligado, e não mesa quieta. */
private const val RESTO = 4
private const val MUDO = 10 * TAXA

fun horasQueCabem(livre: Long) = (livre - RESERVA).coerceAtLeast(0) / (3600.0 * BYTES_POR_SEGUNDO)

class Gravador(
    private val pasta: File,
    private val abre: () -> Microfone,
    private val bateria: Bateria,
    private val livre: () -> Long = { pasta.usableSpace },
    private val espera: Long = 1000,
) {
    private val _estado = MutableStateFlow(Gravando())
    val estado: StateFlow<Gravando> = _estado.asStateFlow()

    @Volatile private var parar = false
    private var fio: Thread? = null

    fun comeca() {
        check(fio == null)
        fio = thread(name = "gravador", priority = Thread.MAX_PRIORITY) { grava() }
    }

    fun pausa(sim: Boolean) = _estado.update { it.copy(pausado = sim) }

    /** Para e espera o último bloco chegar ao disco. */
    fun encerra() {
        parar = true
        fio?.join()
    }

    private fun grava() {
        val motivo = try {
            GravaBlocos(pasta).use(::ouve)
        } catch (e: IOException) {
            // O que já está em disco vale; o motivo aparece na tela e a sessão continua utilizável.
            Parada.DiscoCheio
        }
        _estado.update { it.copy(parada = motivo, nivel = 0f) }
    }

    /** Se o microfone cair no meio, avisa e tenta reabrir até voltar: uma sessão de quatro horas não acaba por isso. */
    private fun ouve(blocos: GravaBlocos): Parada {
        var amostras = 0L
        var falhas = 0
        while (!parar) {
            try {
                abre().use { mic ->
                    val som = ShortArray(TAXA / 10)
                    var olhar = 0
                    var mudo = 0
                    var calado: Aviso? = null
                    while (!parar) {
                        val n = mic.le(som)
                        falhas = 0
                        if (_estado.value.pausado) {
                            blocos.fechaBloco()
                            _estado.update { it.copy(nivel = 0f, blocos = blocos.prontos) }
                            continue
                        }
                        blocos.escreve(som, n)
                        amostras += n
                        var pico = 0
                        for (i in 0 until n) pico = maxOf(pico, abs(som[i].toInt()))
                        mudo = if (pico <= RESTO) minOf(mudo + n, MUDO) else 0
                        val antes = calado
                        calado = if (mic.tomado) Aviso.MicrofoneTomado else if (mudo == MUDO) Aviso.MicrofoneMudo else null
                        if (olhar++ % 50 == 0 || calado != antes) {
                            val sobra = livre()
                            if (sobra < RESERVA) return Parada.DiscoCheio
                            _estado.update { it.copy(avisos = avisos(sobra, calado)) }
                        }
                        _estado.update { it.copy(segundos = amostras.toDouble() / TAXA, nivel = pico / 32768f, blocos = blocos.prontos) }
                    }
                }
            } catch (e: SemMicrofone) {
                if (amostras == 0L && ++falhas == TENTATIVAS_NO_COMECO) return Parada.SemMicrofone
                blocos.fechaBloco()
                _estado.update { it.copy(nivel = 0f, blocos = blocos.prontos, avisos = it.avisos - Aviso.MicrofoneTomado - Aviso.MicrofoneMudo + Aviso.MicrofoneCaiu) }
                Thread.sleep(espera)
            }
        }
        return Parada.Pedida
    }

    private fun avisos(sobra: Long, calado: Aviso?) = buildSet {
        val carga = bateria.carga()
        if (carga != null && carga <= 5) add(Aviso.BateriaNoFim) else if (carga != null && carga <= 15) add(Aviso.BateriaBaixa)
        if (sobra - RESERVA < MEIA_HORA) add(Aviso.PoucoEspaco)
        if (calado != null) add(calado)
    }
}
