package rolou.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import kotlinx.coroutines.launch
import rolou.Rolou
import rolou.dados.Transcricao
import rolou.llm.Funcao
import rolou.llm.comMudancas
import rolou.llm.compara
import rolou.llm.mudancas
import rolou.quantos
import rolou.recursos.Res
import rolou.recursos.check
import rolou.recursos.error
import rolou.tema.Espaco

@Composable
fun TelaRevisao(rolou: Rolou, nav: Navegacao, id: String) {
    val sessoes by rolou.acervo.sessoes.collectAsState()
    val s = sessoes.find { it.id == id }
    if (s == null) { LaunchedEffect(id) { nav.volta() }; return }
    val lida by produceState<Result<Transcricao>?>(null, id) { value = rolou.transcricao(id) }
    val t = lida?.getOrNull()
    val como = t?.let { situacao(rolou, s, it, Funcao.Revisao) }
    val sugeridas = remember(como) { if (t != null && como?.faltam == 0) mudancas(como.feitas, t, rolou.glossario(id)) else null }
    var recusadas by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var salvando by remember { mutableStateOf(false) }
    val escopo = rememberCoroutineScope()
    val termina = { rolou.envios.descarta(id, Funcao.Revisao); nav.volta() }
    val aceitas = sugeridas.orEmpty().filter { it.fala !in recusadas }
    val usa: () -> Unit = {
        salvando = true
        escopo.launch {
            // As sugestões só saem do disco depois que o texto novo entrou.
            if (rolou.corrige(id, t!!.comMudancas(aceitas)).await()) { rolou.recado("Mudanças usadas. O original continua guardado."); termina() }
            salvando = false
        }
    }

    Moldura(
        "Revisão da transcrição", nav::volta,
        rodape = if (sugeridas.isNullOrEmpty()) null else {
            {
                Rodape {
                    Escolhas {
                        Botao("Manter original", { termina() }, tipo = Tipo.Contorno, ligado = !salvando)
                        Botao("Usar ${quantos(aceitas.size, "mudança", "mudanças")}", usa, ligado = aceitas.isNotEmpty() && !salvando)
                    }
                }
            }
        },
    ) {
        when {
            lida != null && t == null -> item { Vazio(Res.drawable.error, "Não deu para abrir a transcrição", "O áudio continua salvo.", erro = true) }
            t == null || como == null -> item { Carregando("Abrindo a revisão") }
            sugeridas == null -> item { Cartao { PedidoLlm(rolou, s, t, Funcao.Revisao, como) } }
            sugeridas.isEmpty() -> item { Vazio(Res.drawable.check, "Nada para mudar", "A LLM não sugeriu mudança em nomes nem em pontuação.") { Botao("Fechar", { termina() }) } }
            else -> {
                item { Text("A LLM sugeriu ${quantos(sugeridas.size, "mudança", "mudanças")} em nomes e pontuação. O texto original continua guardado.") }
                items(sugeridas, { it.fala }) { m ->
                    val fala = t.falas[m.fala]
                    Cartao {
                        Tempo(fala.ini)
                        Diferenca(fala.texto.orEmpty(), m.texto)
                        Marcar("Usar esta mudança", m.fala !in recusadas, { recusadas = if (it) recusadas - m.fala else recusadas + m.fala })
                    }
                }
            }
        }
    }
}

/** O que sai fica riscado e o que entra, sublinhado: a diferença não depende só da cor. */
@Composable
private fun Diferenca(antes: String, depois: String) {
    val c = MaterialTheme.colorScheme
    Text(
        buildAnnotatedString {
            compara(antes, depois).forEachIndexed { i, x ->
                if (i > 0) append(' ')
                if (!x.mudou) { append(x.antes); return@forEachIndexed }
                if (x.antes.isNotEmpty()) withStyle(SpanStyle(c.error, textDecoration = TextDecoration.LineThrough)) { append(x.antes) }
                if (x.antes.isNotEmpty() && x.depois.isNotEmpty()) append(' ')
                if (x.depois.isNotEmpty()) withStyle(SpanStyle(c.primary, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) { append(x.depois) }
            }
        },
        Modifier.semantics { contentDescription = "Era: $antes. Fica: $depois" },
    )
}
