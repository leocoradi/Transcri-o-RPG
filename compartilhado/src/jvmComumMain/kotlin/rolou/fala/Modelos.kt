package rolou.fala

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import rolou.rede.RespostaRuim
import rolou.rede.conecta
import rolou.rede.insiste

class Arquivo(val nome: String, val endereco: String, val bytes: Long, val sha256: String)

private fun hf(repositorio: String, revisao: String, nome: String, bytes: Long, sha256: String, pasta: String = "") =
    Arquivo(pasta + nome, "https://huggingface.co/csukuangfj/$repositorio/resolve/$revisao/$nome", bytes, sha256)

/** Modelos de fala, com a revisão fixa e o hash de cada arquivo: o que não bater é apagado. */
enum class Modelo(val arquivos: List<Arquivo>) {
    /** Detector de voz (Silero), segmentação (pyannote) e assinatura de voz (3D-Speaker). Sempre necessários. */
    Vozes(
        listOf(
            hf("vad", "fba88cd2e921609e7675c3aaf51e0b9b295da4bc", "silero_vad.onnx", 1807522, "a35ebf52fd3ce5f1469b2a36158dba761bc47b973ea3382b3186ca15b1f5af28"),
            hf("sherpa-onnx-pyannote-segmentation-3-0", "9403a6902bb58e3d5ae8c7e77c3422de279db2e0", "model.onnx", 5992913, "220ad67ca923bef2fa91f2390c786097bf305bceb5e261d4af67b38e938e1079", "pyannote-"),
            hf("speaker-embedding-models", "7829dca2f727a909e19d85983779c16db91a8f98", "3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced.onnx", 28281165, "53cab20ba8f2eb2f6e2d89ecc18e88ef3222169b61b4419cbc13666744a4574b"),
        ),
    ),
    /** Whisper large-v3-turbo, em 8 bits. */
    Preciso(
        listOf(
            hf("sherpa-onnx-whisper-turbo", "2ca6ff69fc878651b770880507669577ac41c2ff", "turbo-tokens.txt", 816730, "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"),
            hf("sherpa-onnx-whisper-turbo", "2ca6ff69fc878651b770880507669577ac41c2ff", "turbo-decoder.int8.onnx", 361080764, "20accd02388482eb3a46bd615631adfdc85e1eb2c7db9ea3f02a40ffe6b81547"),
            hf("sherpa-onnx-whisper-turbo", "2ca6ff69fc878651b770880507669577ac41c2ff", "turbo-encoder.int8.onnx", 674716297, "b02dcdf54f348741e93fe732b67d933c8dcb6735655f710640143081db38878b"),
        ),
    ),
    /** Parakeet TDT 0.6B v3, da NVIDIA, em 8 bits. */
    Rapido(
        listOf(
            hf("sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8", "1b9656b62082e659d631466eedad15e7fa75b2e0", "tokens.txt", 93939, "d58544679ea4bc6ac563d1f545eb7d474bd6cfa467f0a6e2c1dc1c7d37e3c35d", "parakeet/"),
            hf("sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8", "1b9656b62082e659d631466eedad15e7fa75b2e0", "joiner.int8.onnx", 6355277, "cbd02f3696e9944970111fb439d9c3fd365a80374565f13f2b9c7007d253fc98", "parakeet/"),
            hf("sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8", "1b9656b62082e659d631466eedad15e7fa75b2e0", "decoder.int8.onnx", 11845274, "0222a86147299d4dee90edf95b6d13827edb42ad8b7c9cf0b2582f030937c0b5", "parakeet/"),
            hf("sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8", "1b9656b62082e659d631466eedad15e7fa75b2e0", "encoder.int8.onnx", 653312901, "75746d7d8c3c386eb12e4a853f97bc821c577f2635aba078777ed3466c5dfd2f", "parakeet/"),
        ),
    ),
}

class SemEspaco(val faltam: Long) : IOException("Falta espaço para o modelo")

class Modelos(private val pasta: File, private val espera: Long = 1000) {
    private fun lugar(a: Arquivo) = File(pasta, a.nome)

    // O arquivo só ganha o nome definitivo depois de conferido, então nome e tamanho certos bastam aqui.
    private fun tem(a: Arquivo) = lugar(a).length() == a.bytes
    private fun parte(a: Arquivo) = File(pasta, a.nome + ".parte")

    fun faltam(arquivos: List<Arquivo>) = arquivos.filterNot(::tem).sumOf { it.bytes - parte(it).length() }

    /** Baixa o que falta, a partir de onde parou. [andou] recebe os bytes que ainda faltam; volta sem terminar se [segue] negar. */
    fun baixa(arquivos: List<Arquivo>, segue: () -> Boolean, andou: (Long) -> Unit) {
        val falta = faltam(arquivos)
        val precisa = falta - pasta.apply { mkdirs() }.usableSpace
        if (precisa > 0) throw SemEspaco(precisa)
        andou(falta)
        for (a in arquivos) {
            if (tem(a)) continue
            var antes = -1L
            while (segue() && parte(a).length() < a.bytes) {
                // Enquanto chegar alguma coisa, a conta de tentativas recomeça: 1 GB em rede ruim cai várias vezes.
                insiste(espera = espera) {
                    if (parte(a).length() > antes) antes = parte(a).length()
                    pedaco(a, segue) { andou(faltam(arquivos)) }
                }
            }
            if (!segue()) return
            confere(a)
        }
    }

    private fun pedaco(a: Arquivo, segue: () -> Boolean, andou: () -> Unit) {
        val parte = parte(a).apply { parentFile?.mkdirs() }
        val c = conecta(a.endereco, if (parte.length() > 0) mapOf("Range" to "bytes=${parte.length()}-") else emptyMap())
        try {
            val continua = c.responseCode == 206
            if (!continua && c.responseCode != 200) throw RespostaRuim(c.responseCode)
            c.inputStream.use { de ->
                FileOutputStream(parte, continua).use { para ->
                    val b = ByteArray(1 shl 16)
                    var desde = 0L
                    while (segue()) {
                        val n = de.read(b)
                        if (n < 0) break
                        para.write(b, 0, n)
                        desde += n
                        if (desde >= 1 shl 20) { desde = 0; andou() }
                    }
                }
            }
            andou()
            if (segue() && parte.length() < a.bytes) throw IOException("A conexão caiu")
        } finally {
            c.disconnect()
        }
    }

    private fun confere(a: Arquivo) {
        val parte = parte(a)
        val soma = MessageDigest.getInstance("SHA-256")
        parte.inputStream().use { e -> val b = ByteArray(1 shl 16); while (true) { val n = e.read(b); if (n < 0) break; soma.update(b, 0, n) } }
        val achado = soma.digest().joinToString("") { "%02x".format(it) }
        if (achado != a.sha256) { parte.delete(); throw IOException("O arquivo ${a.nome} chegou diferente do original") }
        check(parte.renameTo(lugar(a)))
    }

    private fun f(nome: String) = File(pasta, nome)
    fun silero() = Silero(f("silero_vad.onnx"))
    fun vozes(fios: Int) = SeparaVozes(f("pyannote-model.onnx"), f(Modelo.Vozes.arquivos.last().nome), fios)
    fun whisper(fios: Int, nomes: () -> List<String>) = Whisper(pasta, "turbo", fios, nomes)
    fun parakeet(fios: Int) = Parakeet(f("parakeet"), fios)
}
