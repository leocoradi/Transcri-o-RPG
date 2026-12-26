package rolou.audio

import java.io.File
import java.io.RandomAccessFile
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GravacaoTest {
    private val pasta = createTempDirectory("rolou").toFile()

    @AfterTest fun limpa() { pasta.deleteRecursively() }

    private fun rampa(de: Int, n: Int) = ShortArray(n) { ((de + it) % 30_000).toShort() }

    /** Entrega som em pedaços de 100 ms, sem esperar o relógio, até acabar; depois faz o que o teste mandar. */
    private class Falso(@Volatile var total: Int, val noFim: () -> Int = { Thread.sleep(1); 0 }, val tomadoEm: IntRange = IntRange.EMPTY, val mudoEm: IntRange = IntRange.EMPTY) : Microfone {
        var pos = 0
        override val tomado get() = pos in tomadoEm
        override fun le(destino: ShortArray): Int {
            val n = minOf(destino.size, total - pos)
            if (n <= 0) return noFim()
            for (i in 0 until n) destino[i] = if (pos + i in mudoEm) (if (i % 900 == 0) 2 else 0) else ((pos + i) % 30_000).toShort()
            pos += n
            return n
        }
        override fun close() = Unit
    }

    private fun Gravador.espera(quando: (Gravando) -> Boolean): Gravando {
        repeat(5_000) { if (quando(estado.value)) return estado.value; Thread.sleep(2) }
        error("Não chegou no estado esperado: ${estado.value}")
    }

    @Test fun `divide em blocos de um minuto e le de volta igual`() {
        val n = TAXA * 150
        GravaBlocos(pasta).use { g -> var i = 0; while (i < n) { val q = minOf(7_777, n - i); g.escreve(rampa(i, q)); i += q } }
        assertEquals(listOf("00001.wav", "00002.wav", "00003.wav"), pasta.list()!!.sorted())
        val som = Som(pasta)
        assertEquals(n.toLong(), som.amostras)
        val i = TAXA * 60 - 5
        assertContentEquals(rampa(i, 10), som.le(i.toLong(), 10), "leitura que atravessa dois blocos")
        assertEquals(3, som.le(n - 3L, 100).size, "não passa do fim")
        assertEquals(0, som.le(n + 10L, 100).size)
    }

    @Test fun `app fechado no meio do bloco nao perde o que ja foi escrito`() {
        val g = GravaBlocos(pasta)
        g.escreve(rampa(0, TAXA * 90)) // segundo bloco aberto, com o cabeçalho ainda zerado; ninguém chama close
        assertEquals(TAXA * 90L, Som(pasta).amostras)
        RandomAccessFile(File(pasta, "00002.wav"), "rw").use { it.setLength(it.length() - 1) } // amostra pela metade
        assertEquals(TAXA * 90L - 1, Som(pasta).amostras)
        GravaBlocos(pasta).use { it.escreve(rampa(0, TAXA)) } // reabrir não escreve por cima
        assertEquals(TAXA * 91L - 1, Som(pasta).amostras)
    }

    @Test fun `pasta vazia ou so com cabecalho e uma sessao de zero segundos`() {
        assertEquals(0L, Som(pasta).amostras)
        File(pasta, "00001.wav").writeBytes(ByteArray(20))
        assertEquals(0L, Som(pasta).amostras)
    }

    @Test fun `grava, pausa e encerra`() {
        val g = Gravador(pasta, { Falso(TAXA * 70) }, { null }, { Long.MAX_VALUE / 4 })
        g.comeca()
        g.espera { it.segundos == 70.0 }
        g.encerra()
        assertEquals(Parada.Pedida, g.estado.value.parada)
        assertEquals(TAXA * 70L, Som(pasta).amostras)
    }

    @Test fun `disco cheio para sozinho e guarda o que gravou`() {
        var livre = 200L shl 20
        val g = Gravador(pasta, { Falso(Int.MAX_VALUE) }, { null }, { livre.also { livre -= 40L shl 20 } })
        g.comeca()
        val fim = g.espera { it.parada != null }
        assertEquals(Parada.DiscoCheio, fim.parada)
        assertTrue(Som(pasta).segundos > 10)
    }

    @Test fun `microfone que cai no meio volta sozinho e nada se perde`() {
        var vezes = 0
        val g = Gravador(pasta, {
            when (++vezes) {
                1 -> Falso(TAXA * 5, noFim = { throw SemMicrofone("caiu") })
                in 2..6 -> throw SemMicrofone("ainda fora")
                else -> Falso(TAXA * 3)
            }
        }, { null }, { Long.MAX_VALUE / 4 }, espera = 5)
        g.comeca()
        g.espera { Aviso.MicrofoneCaiu in it.avisos }
        g.espera { it.segundos == 8.0 && it.avisos.isEmpty() }
        g.encerra()
        assertEquals(Parada.Pedida, g.estado.value.parada)
        assertEquals(TAXA * 8L, Som(pasta).amostras)
    }

    @Test fun `microfone que nunca abre desiste e diz por que`() {
        val g = Gravador(pasta, { throw SemMicrofone("negado") }, { null }, { Long.MAX_VALUE / 4 }, espera = 5)
        g.comeca()
        assertEquals(Parada.SemMicrofone, g.espera { it.parada != null }.parada)
    }

    @Test fun `disco que falha ao escrever encerra com aviso`() {
        val g = Gravador(pasta, { pasta.deleteRecursively(); Falso(TAXA * 5) }, { null }, { Long.MAX_VALUE / 4 })
        g.comeca()
        assertEquals(Parada.DiscoCheio, g.espera { it.parada != null }.parada)
    }

    @Test fun `avisa ligacao, bateria e espaco`() {
        val g = Gravador(pasta, { Falso(TAXA * 60, tomadoEm = TAXA..Int.MAX_VALUE) }, { 4 }, { 60L shl 20 })
        g.comeca()
        val e = g.espera { Aviso.MicrofoneTomado in it.avisos }
        assertEquals(setOf(Aviso.MicrofoneTomado, Aviso.BateriaNoFim, Aviso.PoucoEspaco), e.avisos)
        g.encerra()
    }

    @Test fun `avisa quando o microfone esta mudo, e para de avisar quando o som volta`() {
        val mic = Falso(TAXA * 14, mudoEm = TAXA * 5 until TAXA * 20)
        val g = Gravador(pasta, { mic }, { null }, { Long.MAX_VALUE / 4 })
        g.comeca()
        assertEquals(emptySet(), g.espera { it.segundos == 14.0 }.avisos, "nove segundos ainda podem ser a mesa quieta")
        mic.total = TAXA * 15
        assertEquals(setOf(Aviso.MicrofoneMudo), g.espera { it.segundos == 15.0 }.avisos)
        mic.total = TAXA * 21
        assertEquals(emptySet(), g.espera { it.segundos == 21.0 }.avisos)
        g.encerra()
    }

    @Test fun `horas que cabem descontam a reserva`() {
        assertEquals(0.0, horasQueCabem(10L shl 20))
        assertEquals(1.0, horasQueCabem((50L shl 20) + 3600 * BYTES_POR_SEGUNDO), 1e-9)
    }
}
