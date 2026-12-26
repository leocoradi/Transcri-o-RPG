package rolou.fala

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.security.MessageDigest
import kotlin.io.path.createTempDirectory
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class ModelosTest {
    private val pasta = createTempDirectory("rolou").toFile()
    private val original = Random(1).nextBytes(3_000_000)
    private val pedidos = mutableListOf<String?>()
    private var atende: (pedido: Int, desde: Int) -> Pair<Int, ByteArray> = { _, desde -> (if (desde > 0) 206 else 200) to original.copyOfRange(desde, original.size) }
    private var cortaEm = Int.MAX_VALUE
    private val servidor = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { t ->
            val faixa = t.requestHeaders.getFirst("Range")
            pedidos += faixa
            val (codigo, corpo) = atende(pedidos.size, faixa?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0)
            t.sendResponseHeaders(codigo, corpo.size.toLong().coerceAtLeast(1))
            runCatching { t.responseBody.write(corpo, 0, minOf(corpo.size, cortaEm)); if (corpo.size <= cortaEm) t.responseBody.close() }
            t.close()
        }
        start()
    }
    private val modelos = Modelos(pasta, espera = 1)
    private val arquivo = Arquivo("m/peso.onnx", "http://127.0.0.1:${servidor.address.port}/x", original.size.toLong(), sha(original))

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @AfterTest fun limpa() { servidor.stop(0); pasta.deleteRecursively() }

    private fun baixa() = modelos.baixa(listOf(arquivo), { true }) {}

    @Test fun `conexao que cai continua do ponto em que parou`() {
        cortaEm = 1_000_000
        baixa()
        assertContentEquals(original, File(pasta, "m/peso.onnx").readBytes())
        assertEquals(0, modelos.faltam(listOf(arquivo)))
        assertEquals(null, pedidos.first())
        assertFalse(pedidos.drop(1).any { it == null }, "depois da primeira queda, pede só o resto: $pedidos")
        val antes = pedidos.size
        baixa()
        assertEquals(antes, pedidos.size, "o que já está pronto não é baixado de novo")
    }

    @Test fun `parar no meio e continuar depois`() {
        var vezes = 0
        modelos.baixa(listOf(arquivo), { ++vezes < 20 }) {}
        val falta = modelos.faltam(listOf(arquivo))
        assertFalse(falta == 0L || falta == original.size.toLong())
        val andou = mutableListOf<Long>()
        modelos.baixa(listOf(arquivo), { true }) { andou += it }
        assertEquals(falta to 0L, andou.first() to andou.last(), "o progresso recomeça de onde parou")
        assertContentEquals(original, File(pasta, "m/peso.onnx").readBytes())
    }

    @Test fun `servidor que ignora o pedaco pedido recomeca do zero`() {
        File(pasta, "m").mkdirs()
        File(pasta, "m/peso.onnx.parte").writeBytes(ByteArray(500))
        atende = { _, _ -> 200 to original }
        baixa()
        assertContentEquals(original, File(pasta, "m/peso.onnx").readBytes())
    }

    @Test fun `arquivo adulterado e recusado e apagado`() {
        atende = { _, _ -> 200 to original.copyOf().also { it[5]++ } }
        assertFailsWith<IOException> { baixa() }
        assertEquals(emptyList(), File(pasta, "m").list()!!.toList())
    }

    @Test fun `erro definitivo nao insiste`() {
        atende = { _, _ -> 404 to ByteArray(1) }
        assertEquals(404, assertFailsWith<rolou.rede.RespostaRuim> { baixa() }.codigo)
        assertEquals(1, pedidos.size)
    }

    @Test fun `erro passageiro insiste`() {
        atende = { n, desde -> if (n < 3) 503 to ByteArray(1) else 200 to original.copyOfRange(desde, original.size) }
        baixa()
        assertEquals(3, pedidos.size)
    }

    @Test fun `sem espaco nem comeca`() {
        assertFailsWith<SemEspaco> { modelos.baixa(listOf(Arquivo("gigante", arquivo.endereco, Long.MAX_VALUE / 2, "")), { true }) {} }
        assertEquals(0, pedidos.size)
    }

    @Test fun `enderecos fixam a revisao e os hashes tem o tamanho certo`() {
        for (a in Modelo.entries.flatMap { it.arquivos }) {
            assertEquals(64, a.sha256.length)
            assertEquals(40, a.endereco.substringAfter("/resolve/").substringBefore('/').length)
        }
        assertEquals(Modelo.entries.sumOf { it.arquivos.size }, Modelo.entries.flatMap { it.arquivos }.map { it.nome }.toSet().size)
    }
}
