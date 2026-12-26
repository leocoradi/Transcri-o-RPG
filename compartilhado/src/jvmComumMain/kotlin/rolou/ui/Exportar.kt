package rolou.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rolou.Rolou
import rolou.dados.Sessao
import rolou.dados.Transcricao
import rolou.data
import rolou.duracao
import rolou.exporta.Documento
import rolou.exporta.Parte
import rolou.exporta.markdown
import rolou.exporta.partes
import rolou.exporta.pdf
import rolou.exporta.txt
import rolou.llm.Funcao
import rolou.paraCopiar
import rolou.recursos.Res
import rolou.recursos.content_copy
import rolou.recursos.download
import rolou.resumo.narrativo
import rolou.resumo.resumoBasico
import rolou.salvaArquivo

private enum class Formato(val nome: String, val fim: String, val tipo: String) {
    Markdown("Markdown", "md", "text/markdown"), Txt("TXT", "txt", "text/plain"), Pdf("PDF", "pdf", "application/pdf")
}

fun Rolou.documento(s: Sessao, partes: List<Parte>) =
    Documento(s.nome, listOfNotNull(acervo.campanhas.value.find { it.id == s.campanha }?.nome, data(s.inicio), duracao(s.segundos)).joinToString(", "), partes)

/** Copia um texto e avisa quando deu certo. */
@Composable
fun copiador(rolou: Rolou): (recado: String, texto: () -> String) -> Unit {
    val area = LocalClipboard.current
    val escopo = rememberCoroutineScope()
    return { recado, texto ->
        escopo.launch {
            val pronto = withContext(Dispatchers.Default) { texto() }
            // O Android recusa textos de cerca de 1 MB, e o computador falha se outro programa estiver com a área presa.
            rolou.recado(try { area.setClipEntry(paraCopiar(pronto)); recado } catch (e: RuntimeException) { "Não deu para copiar um texto deste tamanho. Exporte o arquivo." })
        }
    }
}

@Composable
fun FolhaExportar(rolou: Rolou, s: Sessao, t: Transcricao, fecha: () -> Unit) = Folha("Copiar ou exportar", fecha) {
    val copia = copiador(rolou)
    val escopo = rememberCoroutineScope()
    val salva = salvaArquivo { deu -> rolou.recado(if (deu) "Arquivo salvo." else "Não deu para salvar o arquivo. Veja se há espaço livre."); if (deu) fecha() }
    val como = situacao(rolou, s, t, Funcao.Resumo)
    val opcoes = listOfNotNull<Pair<String, () -> List<Parte>>>(
        "Transcrição" to { partes(t) },
        "Resumo básico" to { partes(resumoBasico(s, t, rolou.glossario(s.id)), t) },
        if (como?.faltam == 0) "Resumo narrativo" to { partes(narrativo(como.feitas), t) } else null,
    )
    var fora by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var formato by rememberSaveable { mutableStateOf(Formato.Markdown) }
    var fazendo by remember { mutableStateOf(false) }
    val monta = { rolou.documento(s, opcoes.filter { it.first !in fora }.flatMap { it.second() }) }
    val algo = fora.size < opcoes.size

    Secao("O quê")
    for ((nome, _) in opcoes) Marcar(nome, nome !in fora, { fora = if (it) fora - nome else fora + nome })
    Secao("Formato do arquivo")
    for (f in Formato.entries) Escolher(f.nome, formato == f, { formato = f })
    Escolhas {
        Botao("Copiar texto", { copia("Texto copiado.") { monta().txt() } }, tipo = Tipo.Contorno, icone = Res.drawable.content_copy, ligado = algo)
        Botao(if (fazendo) "Preparando" else "Exportar arquivo", {
            fazendo = true
            escopo.launch {
                val bytes = withContext(Dispatchers.Default) {
                    when (formato) {
                        Formato.Markdown -> monta().markdown().toByteArray()
                        Formato.Txt -> monta().txt().toByteArray()
                        Formato.Pdf -> monta().pdf(Res.readBytes("files/pdf.ttf"))
                    }
                }
                fazendo = false
                salva(s.nome.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "-") + "." + formato.fim, formato.tipo, bytes)
            }
        }, icone = Res.drawable.download, ligado = algo && !fazendo)
    }
}
