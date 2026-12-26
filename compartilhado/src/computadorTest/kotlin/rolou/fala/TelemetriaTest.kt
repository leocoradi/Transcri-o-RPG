package rolou.fala

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import rolou.abreOnnx

/** Processo à parte: o que a função muda só vale se o ONNX Runtime ainda não tiver carregado. */
internal object AbreOnnx {
    @JvmStatic
    fun main(args: Array<String>) {
        abreOnnx()
    }
}

class TelemetriaTest {
    @Test
    fun `a biblioteca de fala nao guarda identificador do aparelho para mandar dados de uso`() {
        val casa = createTempDirectory("rolou").toFile()
        val java = File(System.getProperty("java.home"), "bin/java").path
        val filho = ProcessBuilder(java, "-cp", System.getProperty("java.class.path"), AbreOnnx::class.java.name).inheritIO()
        filho.environment().apply { remove("ORT_DISABLE_TELEMETRY"); remove("XDG_CACHE_HOME"); put("HOME", casa.path); put("LOCALAPPDATA", casa.path) }
        assertEquals(0, filho.start().waitFor())
        assertEquals(emptyList(), casa.walk().filter { it.isFile }.map { it.relativeTo(casa).path }.toList())
        casa.deleteRecursively()
    }
}
