package rolou.dados

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import rolou.audio.Som

internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** Escreve ao lado e troca de uma vez: um corte de energia deixa o arquivo antigo ou o novo, nunca metade. */
internal fun File.gravaInteiro(texto: String) {
    parentFile?.mkdirs()
    val novo = File("$path.novo")
    FileOutputStream(novo).use { it.write(texto.toByteArray()); it.fd.sync() }
    Files.move(novo.toPath(), toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
}

/** Campanhas e sessões em arquivos na pasta do app. Cada sessão é uma pasta, então apagar a pasta apaga tudo dela. */
class Acervo(private val raiz: File) {
    private val arquivoCampanhas = File(raiz, "campanhas.json")
    private val pastaSessoes = File(raiz, "sessoes")
    private val _campanhas: MutableStateFlow<List<Campanha>>
    private val _sessoes: MutableStateFlow<List<Sessao>>
    val campanhas: StateFlow<List<Campanha>> get() = _campanhas.asStateFlow()
    val sessoes: StateFlow<List<Sessao>> get() = _sessoes.asStateFlow()

    init {
        pastaSessoes.listFiles { f -> f.name.endsWith(APAGANDO) }.orEmpty().forEach { it.deleteRecursively() }
        _campanhas = MutableStateFlow(if (arquivoCampanhas.exists()) json.decodeFromString(arquivoCampanhas.readText()) else emptyList())
        _sessoes = MutableStateFlow(
            pastaSessoes.listFiles().orEmpty().mapNotNull { p ->
                File(p, "sessao.json").takeIf { it.exists() }?.let { json.decodeFromString<Sessao>(it.readText()) }
            }.map(::recupera).sortedByDescending { it.inicio },
        )
    }

    fun pasta(sessao: String) = File(pastaSessoes, sessao)
    fun pastaSom(sessao: String) = File(pasta(sessao), "som")
    fun som(sessao: String) = Som(pastaSom(sessao))

    /** O app fechou no meio da gravação: o que chegou ao disco vira uma sessão normal, pronta para transcrever. */
    private fun recupera(s: Sessao): Sessao = when (s.etapa) {
        Etapa.Gravando -> s.copy(etapa = Etapa.Fila, segundos = som(s.id).segundos).also(::escreve)
        else -> s
    }

    @Synchronized
    fun salva(c: Campanha) {
        val novas = (_campanhas.value.filter { it.id != c.id } + c).sortedBy { it.nome.lowercase() }
        arquivoCampanhas.gravaInteiro(json.encodeToString(novas))
        _campanhas.value = novas
    }

    @Synchronized
    fun salva(s: Sessao) {
        escreve(s)
        _sessoes.value = (_sessoes.value.filter { it.id != s.id } + s).sortedByDescending { it.inicio }
    }

    /** Muda a versão atual, e não a que a tela tinha em mãos: a transcrição pode estar andando ao mesmo tempo. */
    @Synchronized
    fun muda(sessao: String, como: (Sessao) -> Sessao) {
        _sessoes.value.find { it.id == sessao }?.let { salva(como(it)) }
    }

    private fun escreve(s: Sessao) = File(pasta(s.id), "sessao.json").gravaInteiro(json.encodeToString(s))

    fun transcricao(sessao: String): Transcricao? =
        File(pasta(sessao), "transcricao.json").takeIf { it.exists() }?.let { json.decodeFromString(it.readText()) }

    fun salva(sessao: String, t: Transcricao) = File(pasta(sessao), "transcricao.json").gravaInteiro(json.encodeToString(t))

    /** Áudio, amostras, transcrição e resumos. A pasta some da lista antes de começar a apagar. */
    @Synchronized
    fun apaga(sessao: String) {
        val p = pasta(sessao)
        val indo = File(pastaSessoes, sessao + APAGANDO)
        if (p.exists()) Files.move(p.toPath(), indo.toPath(), ATOMIC_MOVE)
        _sessoes.value = _sessoes.value.filter { it.id != sessao }
        check(indo.deleteRecursively()) { "Parte dos arquivos não pôde ser apagada; o app tenta de novo quando abrir" }
    }

    private companion object { const val APAGANDO = ".apagando" }
}
