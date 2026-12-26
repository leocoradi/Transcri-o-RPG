package rolou.audio

import java.io.Closeable
import kotlin.concurrent.thread
import kotlin.math.min
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Quanto som o sistema pode guardar na fila de saída: 200 ms. */
const val FILA = TAXA / 5

/** Alto-falante, 16 kHz mono. [escreve] espera ter lugar na fila do sistema; fechar corta o que ainda não tocou. */
interface Saida : Closeable { fun escreve(som: ShortArray) }

data class Tocando(val sessao: String? = null, val posicao: Double = 0.0, val total: Double = 0.0, val tocando: Boolean = false, val ate: Double = 0.0)

class Tocador(private val abre: () -> Saida) {
    private val _estado = MutableStateFlow(Tocando())
    val estado: StateFlow<Tocando> = _estado.asStateFlow()
    private var som: Som? = null
    @Volatile private var vez = 0

    /** Deixa a sessão pronta para tocar. Trocar de sessão para o som da anterior. */
    fun abre(sessao: String, som: Som) {
        if (_estado.value.sessao == sessao) return
        fecha()
        this.som = som
        _estado.value = Tocando(sessao, total = som.segundos)
    }

    fun fecha() {
        vez++
        som = null
        _estado.value = Tocando()
    }

    /** Toca de um ponto ao outro; sem [ate], até o fim. */
    fun toca(de: Double = _estado.value.posicao, ate: Double = _estado.value.total) {
        val s = som ?: return
        val comeco = if (de >= ate) 0.0 else de
        val minha = ++vez
        _estado.update { it.copy(posicao = comeco, tocando = true, ate = ate) }
        thread(name = "tocador", isDaemon = true) {
            var p = (comeco * TAXA).toLong()
            val fim = min((ate * TAXA).toLong(), s.amostras)
            runCatching {
                abre().use { saida ->
                    while (vez == minha && p < fim) {
                        val x = s.le(p, min(TAXA / 10L, fim - p).toInt())
                        saida.escreve(x)
                        p += x.size
                        if (vez == minha) _estado.update { it.copy(posicao = p.toDouble() / TAXA) }
                    }
                    // Empurra o fim da fala para fora da fila do sistema antes de fechar.
                    if (vez == minha) saida.escreve(ShortArray(FILA))
                }
            }
            if (vez == minha) _estado.update { it.copy(tocando = false) }
        }
    }

    fun pausa() {
        vez++
        _estado.update { it.copy(tocando = false) }
    }

    fun vaiPara(segundos: Double) {
        val e = _estado.value
        val p = segundos.coerceIn(0.0, e.total)
        if (e.tocando) toca(p) else _estado.update { it.copy(posicao = p) }
    }
}
