package rolou.llm

import java.io.File
import javax.crypto.spec.SecretKeySpec
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ChavesTest {
    private val pasta = createTempDirectory("rolou").toFile()
    private val arquivo = File(pasta, "chaves.json")
    private val segredo = "sk-teste-0123456789abcdef4f2a"
    private fun mestra(n: Int) = SecretKeySpec(ByteArray(32) { n.toByte() }, "AES")
    @AfterTest fun limpa() { pasta.deleteRecursively() }

    private fun Conta.leva() = cabecalhos.values.first()

    @Test fun `guarda cifrada, abre depois de reiniciar e apaga`() {
        val c = Chaves(arquivo, { mestra(1) }).cadastra(Provedor.OpenAI, "Pessoal", segredo)
        assertFalse(segredo.dropLast(4) in arquivo.readText() || "teste-0123" in arquivo.readText(), "a chave aberta foi para o disco")
        assertEquals("4f2a", c.fim)
        val outra = Chaves(arquivo, { mestra(1) })
        assertEquals("Bearer $segredo", outra.conta(outra.lista.value.single()).leva())
        outra.apaga(c.id)
        assertFalse(c.cifrada in arquivo.readText())
        assertEquals(emptyList(), Chaves(arquivo, { mestra(1) }).lista.value)
    }

    @Test fun `a mesma chave cifrada duas vezes nao se repete no arquivo`() {
        val chaves = Chaves(arquivo, { mestra(1) })
        assertNotEquals(chaves.cadastra(Provedor.Groq, "a", segredo).cifrada, chaves.cadastra(Provedor.Groq, "a", segredo).cifrada)
    }

    @Test fun `cofre trocado, fechado ou arquivo mexido nao abre a chave`() {
        val c = Chaves(arquivo, { mestra(1) }).cadastra(Provedor.OpenAI, "Pessoal", segredo)
        val trocado = Chaves(arquivo, { mestra(2) })
        assertFailsWith<CofreFechado> { trocado.conta(c) }
        assertTrue(trocado.fechado.value)
        assertFailsWith<CofreFechado> { Chaves(arquivo, { error("sem cofre") }).conta(c) }
        val certo = Chaves(arquivo, { mestra(1) })
        assertFailsWith<CofreFechado> { certo.conta(c.copy(provedor = Provedor.Groq)) }
        assertFailsWith<CofreFechado> { certo.conta(c.copy(cifrada = "lixo")) }
        assertEquals("Bearer $segredo", certo.conta(c).leva())
        assertFalse(certo.fechado.value, "voltou a abrir")
    }

    @Test fun `sem cofre a chave nao e guardada`() {
        val chaves = Chaves(arquivo, { error("sem cofre") })
        assertFailsWith<CofreFechado> { chaves.cadastra(Provedor.OpenAI, "Pessoal", segredo) }
        assertFalse(arquivo.exists())
        assertEquals(emptyList(), chaves.lista.value)
    }

    @Test fun `so cria chave mestra ao guardar`() {
        val pedidos = mutableListOf<Boolean>()
        val chaves = Chaves(arquivo, { cria -> pedidos += cria; mestra(1) })
        chaves.conta(chaves.cadastra(Provedor.OpenAI, "Pessoal", segredo))
        assertEquals(listOf(true, false), pedidos)
    }
}
