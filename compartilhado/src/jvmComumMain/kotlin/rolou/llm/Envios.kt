package rolou.llm

import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import rolou.dados.Acervo
import rolou.dados.Diario
import rolou.dados.DiscoRecusou
import rolou.dados.Transcricao
import rolou.rede.RespostaRuim

/** O texto que está indo para uma LLM agora. */
data class Envio(val sessao: String, val funcao: Funcao, val parte: Int, val de: Int) {
    val fracao get() = (parte - 1f) / de
}

/** O que já voltou da LLM para uma sessão, quantas partes faltam e quanto deve custar, em dólar, enviá-las. */
class Situacao(val feitas: List<Feita>, val faltam: Int, val custo: Double?)

/** Um envio de texto por vez. Cada parte que volta fica no disco antes de a seguinte sair. */
class Envios(private val acervo: Acervo, private val chaves: Chaves, private val escopo: CoroutineScope, private val uso: (Funcao) -> Pair<Chave, Uso>?, private val glossario: (String) -> List<String>) {
    internal val _atual = MutableStateFlow<Envio?>(null)
    val atual: StateFlow<Envio?> = _atual.asStateFlow()
    internal val _falhas = MutableStateFlow(emptyMap<Pair<String, Funcao>, String>())
    /** Por que o último envio de cada sessão e função parou. */
    val falhas: StateFlow<Map<Pair<String, Funcao>, String>> = _falhas.asStateFlow()
    private val _terminados = MutableStateFlow(0)
    /** Quantos envios já acabaram, bem ou mal. É o sinal para reler o disco: um envio curto pode passar por [atual] sem a tela ver. */
    val terminados: StateFlow<Int> = _terminados.asStateFlow()
    @Volatile private var parar = false
    @Volatile private var conta: Conta? = null

    private fun partes(id: String, f: Funcao, t: Transcricao) =
        EmPartes(f, Diario(File(acervo.pasta(id), "${f.name.lowercase()}.jsonl")), t, glossario(id), minOf(f.porParte, uso(f)?.first?.provedor?.porParte ?: f.porParte))

    fun situacao(id: String, f: Funcao, t: Transcricao): Situacao = partes(id, f, t).let { p -> Situacao(p.feitas(), p.faltam(), uso(f)?.let { p.custo(it.second) }) }

    fun envia(id: String, f: Funcao, t: Transcricao) {
        val (chave, u) = uso(f) ?: return
        if (!_atual.compareAndSet(null, Envio(id, f, 1, 1))) return
        parar = false
        _falhas.update { it - (id to f) }
        escopo.launch {
            try {
                partes(id, f, t).envia(chaves.conta(chave).also { conta = it }, u.modelo, { !parar }) { parte, de -> _atual.value = Envio(id, f, parte, de) }
            } catch (e: Exception) {
                _falhas.update { it + ((id to f) to motivo(e, chave.provedor, u.modelo)) }
            } finally {
                _terminados.update { it + 1 }
                _atual.value = null
            }
        }
    }

    /** Termina a parte que já foi, porque ela pode ser cobrada, e não manda a próxima. O modelo do computador para na hora. */
    fun para() { parar = true; conta?.takeIf { it.provedor == Provedor.Local }?.larga() }

    /** Quem troca de provedor ou de modelo não precisa mais ver por que o anterior falhou. */
    fun esqueceFalhas(f: Funcao) = _falhas.update { it.filterKeys { (_, de) -> de != f } }

    /** Joga fora o que a LLM devolveu. */
    fun descarta(id: String, f: Funcao) = File(acervo.pasta(id), "${f.name.lowercase()}.jsonl").delete()
}

/** O que dizer quando um envio falha. O corpo da resposta fica de fora: pode repetir o que foi enviado. */
internal fun motivo(e: Exception, p: Provedor, modelo: String): String = (if (p == Provedor.Local) motivoLocal(e, modelo) else null) ?: when (e) {
    is CofreFechado -> "Não deu para abrir o cofre de chaves. Cadastre a chave de novo em Ajustes."
    is Recusa -> "O filtro de conteúdo d${p.comArtigo} barrou este trecho. Outro provedor ou modelo pode aceitar."
    is RespostaInutil -> "O modelo $modelo devolveu uma resposta fora do formato. Tente de novo ou troque o modelo."
    is SemResposta, is SocketTimeoutException -> "O provedor não respondeu."
    is DiscoRecusou -> "Não deu para gravar a resposta no aparelho. Veja se há espaço livre."
    is RespostaRuim -> when (e.codigo) {
        401, 403 -> "O provedor recusou a chave. Confira em Ajustes."
        404 -> "O provedor não conhece o modelo $modelo."
        402, 429 -> "O limite de uso ou o crédito da chave acabou. Tente mais tarde ou confira no site do provedor."
        in 500..599 -> "O provedor não respondeu."
        else -> "O provedor não aceitou o pedido. Veja se o modelo $modelo serve para isto."
    }
    is IOException -> "A conexão caiu."
    else -> "Algo falhou neste envio."
}

/** No computador, o que costuma faltar é o programa aberto, o modelo baixado ou a memória. */
private fun motivoLocal(e: Exception, modelo: String) = when {
    e is ConnectException -> "O Ollama não está aberto neste computador. Abra o programa e tente de novo."
    e is RespostaRuim && e.codigo == 404 ->
        if (modelo.endsWith("cloud", ignoreCase = true)) "O modelo $modelo roda nos servidores da Ollama, fora deste computador. Escolha um que esteja baixado aqui."
        else "O Ollama deste computador não tem o modelo $modelo. Para baixar, use no terminal: ollama pull $modelo"
    e is RespostaRuim && e.codigo >= 500 -> "O Ollama não conseguiu rodar o modelo $modelo. Ele pode ser grande demais para a memória deste computador."
    else -> null
}
