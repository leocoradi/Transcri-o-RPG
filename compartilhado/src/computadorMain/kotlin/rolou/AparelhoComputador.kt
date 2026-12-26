package rolou

import ai.onnxruntime.OrtEnvironment
import com.github.javakeyring.Keyring
import com.github.javakeyring.PasswordAccessException
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinBase
import java.awt.Toolkit
import java.io.File
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import org.bytedeco.javacpp.Loader
import org.bytedeco.javacpp.presets.javacpp
import rolou.audio.Bateria
import rolou.audio.Microfone
import rolou.audio.Saida

private enum class Sistema { Windows, Mac, Linux }

private val SISTEMA = System.getProperty("os.name").lowercase().let { if (it.startsWith("win")) Sistema.Windows else if ("mac" in it) Sistema.Mac else Sistema.Linux }

/** Abre o ONNX Runtime. Vem antes de tudo: duas bibliotecas o trazem e, no Windows, a primeira carregada serve às duas; só esta tem tudo. */
fun abreOnnx() {
    // Ele manda dados de uso e um identificador do aparelho à Microsoft, salvo se esta variável existir quando carrega.
    // O Java não muda as variáveis do próprio processo; a biblioteca C do sistema muda.
    val erro = if (SISTEMA == Sistema.Windows) Function.getFunction("ucrtbase", "_putenv_s").invokeInt(arrayOf<Any>("ORT_DISABLE_TELEMETRY", "1"))
    else Function.getFunction("c", "setenv").invokeInt(arrayOf<Any>("ORT_DISABLE_TELEMETRY", "1", 1))
    check(erro == 0) { "Não deu para desligar o envio de dados de uso" }
    // No Windows ele precisa da msvcp140_1.dll, que só existe em quem instalou o Visual C++. O pacote do ffmpeg traz uma cópia.
    if (SISTEMA == Sistema.Windows) Loader.load(javacpp::class.java)
    // A versão do Windows não olha a variável, só este pedido.
    OrtEnvironment.getEnvironment().setTelemetry(false)
}

class AparelhoComputador : Aparelho {
    override val pasta: File = when (SISTEMA) {
        Sistema.Windows -> File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "Rolou")
        Sistema.Mac -> File(System.getProperty("user.home"), "Library/Application Support/Rolou")
        Sistema.Linux -> File(System.getenv("XDG_DATA_HOME") ?: (System.getProperty("user.home") + "/.local/share"), "rolou")
    }
    // Metade dos núcleos que o sistema mostra: os outros costumam ser virtuais e não aceleram os modelos.
    override val fios = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 8)

    @Volatile private var carga: Int? = null
    override val bateria = Bateria { carga }
    override val internet = MutableStateFlow(temRede())

    init {
        thread(name = "sentinela", isDaemon = true) {
            var volta = 0
            while (true) {
                internet.value = temRede()
                if (volta++ % 6 == 0) carga = runCatching(::cargaDaBateria).getOrNull()
                Thread.sleep(10_000)
            }
        }
    }

    override val temOllama = true
    override val dicaDeTela = "Pode minimizar a janela, mas deixe a tampa do notebook aberta."

    override fun microfone(): Microfone = MicrofoneDoComputador()
    override fun saida(): Saida = SaidaDoComputador()
    override fun alerta(titulo: String, texto: String) = Toolkit.getDefaultToolkit().beep()

    /** Fica no Gerenciador de Credenciais do Windows, nas Chaves do macOS ou no GNOME Keyring/KWallet do Linux. */
    @Synchronized
    override fun chaveMestra(cria: Boolean): SecretKey = Keyring.create().use { cofre ->
        val guardada = try {
            cofre.getPassword("Rolou", "chave mestra")
        } catch (e: PasswordAccessException) {
            if (!cria) throw e
            Base64.getEncoder().encodeToString(ByteArray(32).also(SecureRandom()::nextBytes)).also { cofre.setPassword("Rolou", "chave mestra", it) }
        }
        SecretKeySpec(Base64.getDecoder().decode(guardada), "AES")
    }

    // Sem isto o computador dorme por falta de uso no meio de um trabalho longo. O primeiro valor diz se o pedido foi feito para gravar.
    private var acordado: Pair<Boolean, AutoCloseable>? = null

    @Synchronized
    override fun trabalho(t: Trabalho?) {
        val gravando = t is Trabalho.Gravando
        if (t != null && acordado?.first == gravando) return
        acordado?.second?.close()
        acordado = if (t == null) null else runCatching { gravando to ficaAcordado(gravando) }.getOrNull()
    }

    private fun ficaAcordado(gravando: Boolean): AutoCloseable {
        if (SISTEMA == Sistema.Windows) {
            // Na bateria, muitos notebooks derrubam este pedido 5 minutos depois do prazo de dormir, salvo se a tela ficar acesa.
            // A transcrição continua de onde parou quando eles acordam; a gravação perderia a sessão, e por isso segura a tela.
            val estado = WinBase.ES_CONTINUOUS or WinBase.ES_SYSTEM_REQUIRED or if (gravando) WinBase.ES_DISPLAY_REQUIRED else 0
            // O pedido vale enquanto a thread que o fez existir.
            val t = thread(name = "acordado", isDaemon = true) {
                Kernel32.INSTANCE.SetThreadExecutionState(estado)
                runCatching { Thread.sleep(Long.MAX_VALUE) }
            }
            return AutoCloseable { t.interrupt() }
        }
        val eu = ProcessHandle.current().pid().toString()
        val p = if (SISTEMA == Sistema.Mac) ProcessBuilder("caffeinate", "-i", "-w", eu)
        else ProcessBuilder("systemd-inhibit", "--what=idle:sleep", "--who=Rolou", "--why=Gravando ou transcrevendo", "tail", "--pid=$eu", "-f", "/dev/null")
        return p.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().let { AutoCloseable { it.destroy() } }
    }
}

private fun temRede() = runCatching { NetworkInterface.networkInterfaces().anyMatch { it.isUp && !it.isLoopback && it.inetAddresses.hasMoreElements() } }.getOrDefault(true)

/** Carga em %, ou null na tomada ou sem bateria. */
private fun cargaDaBateria(): Int? = when (SISTEMA) {
    // SYSTEM_POWER_STATUS: o byte 0 diz se está na tomada (0 é não) e o byte 2 é a carga (255 é desconhecida, -1 aqui).
    Sistema.Windows -> Memory(12).let { s ->
        val leu = Function.getFunction("kernel32", "GetSystemPowerStatus").invokeInt(arrayOf(s)) != 0
        if (leu && s.getByte(0).toInt() == 0) s.getByte(2).toInt().takeIf { it in 0..100 } else null
    }
    Sistema.Mac -> bateriaDoMac(ProcessBuilder("pmset", "-g", "batt").start().inputStream.bufferedReader().use { it.readText() })
    Sistema.Linux -> File("/sys/class/power_supply").listFiles { f -> f.name.startsWith("BAT") }.orEmpty().firstOrNull()?.let { b ->
        if (File(b, "status").readText().trim() == "Discharging") File(b, "capacity").readText().trim().toInt() else null
    }
}

internal fun bateriaDoMac(saida: String): Int? = if ("'Battery Power'" in saida) Regex("(\\d+)%").find(saida)?.groupValues?.get(1)?.toInt() else null
