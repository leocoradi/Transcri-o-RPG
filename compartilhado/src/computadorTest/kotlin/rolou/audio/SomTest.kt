package rolou.audio

import kotlin.io.path.createTempDirectory
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SomTest {
    private fun converte(de: Int, hertz: Double, pedaco: Int): ShortArray {
        val x = FloatArray(de * 2) { (0.5 * sin(2 * PI * hertz * it / de)).toFloat() }
        val r = Reamostra(de)
        return x.toList().chunked(pedaco).fold(ShortArray(0)) { s, p -> s + r.entra(p.toFloatArray()) } + r.acaba()
    }

    private fun forca(s: ShortArray) = sqrt(s.drop(400).dropLast(400).sumOf { (it / 32767.0) * (it / 32767.0) } / (s.size - 800))

    @Test fun `mantem a voz, a duracao e o tempo certo`() {
        for (de in listOf(8000, 11025, 16000, 22050, 44100, 48000)) {
            val s = converte(de, 1000.0, 1152)
            assertEquals(2.0, s.size / TAXA.toDouble(), 0.003, "duração vindo de $de Hz")
            val erro = (800 until s.size - 800).maxOf { abs(s[it] / 32767.0 - 0.5 * sin(2 * PI * 1000 * it / TAXA)) }
            assertTrue(erro < 0.01, "$de Hz: erro $erro")
        }
    }

    @Test fun `tira o agudo que nao cabe em 16 kHz`() {
        assertTrue(forca(converte(48000, 11_000.0, 4096)) < 0.004)
        assertTrue(forca(converte(44100, 15_000.0, 1000)) < 0.004)
    }

    @Test fun `o tamanho dos pedacos nao muda o resultado`() {
        assertEquals(converte(44100, 440.0, 44100 * 2).toList(), converte(44100, 440.0, 7).toList())
    }

    @Test fun `toca do ponto pedido ate o fim do trecho`() {
        val pasta = createTempDirectory("rolou").toFile()
        try {
            GravaBlocos(pasta).use { it.escreve(ShortArray(TAXA * 3) { i -> (i / 100).toShort() }) }
            val ouvido = mutableListOf<Short>()
            val t = Tocador { object : Saida { override fun escreve(som: ShortArray) { ouvido += som.toList() }; override fun close() = Unit } }
            fun espera(ok: () -> Boolean) { repeat(2000) { if (ok()) return; Thread.sleep(2) }; error("${t.estado.value}") }
            t.toca()
            assertEquals(Tocando(), t.estado.value, "sem sessão aberta não acontece nada")
            t.abre("a", Som(pasta))
            t.toca(1.0, 1.25)
            espera { !t.estado.value.tocando }
            assertEquals((TAXA until TAXA * 5 / 4).map { (it / 100).toShort() } + List(FILA) { 0 }, ouvido)
            assertEquals(1.25, t.estado.value.posicao, 1e-6)
            t.vaiPara(99.0)
            assertEquals(3.0, t.estado.value.posicao)
            t.toca()
            espera { !t.estado.value.tocando }
            assertEquals(3.0, t.estado.value.posicao, 1e-6)
            t.fecha()
            assertEquals(null, t.estado.value.sessao)
        } finally {
            pasta.deleteRecursively()
        }
    }
}
