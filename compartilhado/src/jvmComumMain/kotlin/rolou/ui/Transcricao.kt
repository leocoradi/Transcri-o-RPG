package rolou.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import rolou.Rolou
import rolou.dados.Fala
import rolou.dados.Sessao
import rolou.dados.Transcricao
import rolou.duracao
import rolou.fala.INAUDIVEL
import rolou.quantos
import rolou.porcento
import rolou.recursos.Res
import rolou.recursos.add
import rolou.recursos.bookmark
import rolou.recursos.check
import rolou.recursos.close
import rolou.recursos.edit
import rolou.recursos.merge
import rolou.recursos.pause
import rolou.recursos.play_arrow
import rolou.recursos.search
import rolou.resumo.acha
import rolou.tema.Espaco
import rolou.tema.LocalCoresRolou

private class Exibida(val indice: Int, val fala: Fala, val marcada: Boolean, val achados: List<IntRange>)

/** Fica preso no alto da tela: dentro da lista, só apareceria com ela no começo. */
@Composable
fun CampoDeBusca(busca: String, buscou: (String?) -> Unit) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    Box(Modifier.fillMaxWidth().padding(Espaco.e4, Espaco.e2), Alignment.Center) {
        OutlinedTextField(
            busca, buscou, Modifier.widthIn(max = 640.dp).fillMaxWidth().focusRequester(foco), label = { Text("Buscar na transcrição") }, singleLine = true, shape = MaterialTheme.shapes.small,
            trailingIcon = { BotaoIcone(Res.drawable.close, "Fechar busca", { buscou(null) }) },
        )
    }
}

fun LazyListScope.abaTranscricao(rolou: Rolou, s: Sessao, t: Transcricao, procura: String, soMarcados: Boolean, marcou: (Boolean) -> Unit, corrige: (Transcricao) -> Unit) {
    val marcadas = s.marcas.mapTo(HashSet()) { t.falaEm(it).coerceAtLeast(0) }
    val linhas = t.falas.mapIndexedNotNull { i, f ->
        val achados = if (procura.isEmpty()) emptyList() else acha(f.texto.orEmpty(), procura)
        if (procura.isNotEmpty() && achados.isEmpty() || soMarcados && i !in marcadas) null else Exibida(i, f, i in marcadas, achados)
    }
    if (procura.isNotEmpty()) item("achados") { Detalhe(quantos(linhas.size, "trecho", "trechos"), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    item("filtro") { Marcar("Só momentos marcados", soMarcados, marcou) }
    if (linhas.isEmpty()) item("nada") {
        if (procura.isEmpty() && soMarcados) Vazio(Res.drawable.bookmark, "Nenhum momento marcado", "Marque durante a gravação ou pelo botão embaixo, enquanto ouve.")
        else if (procura.isEmpty()) Vazio(Res.drawable.search, "Nenhuma fala neste áudio", "O app não encontrou voz para transcrever.")
        else Vazio(Res.drawable.search, "Nada encontrado", "Confira a grafia ou procure um trecho do nome.")
    }
    items(linhas, { it.indice }) { l -> LinhaDaFala(rolou, s, t, l, corrige) }
}

@Composable
private fun LinhaDaFala(rolou: Rolou, s: Sessao, t: Transcricao, l: Exibida, corrige: (Transcricao) -> Unit) {
    val f = l.fala
    val c = MaterialTheme.colorScheme
    val som = LocalCoresRolou.current.som
    val tocando by remember(s.id, f) {
        rolou.tocador.estado.map { it.sessao == s.id && it.tocando && it.posicao >= f.ini && it.posicao < f.fim }.distinctUntilChanged()
    }.collectAsState(false)
    var escolhendo by rememberSaveable { mutableStateOf(false) }
    var original by rememberSaveable { mutableStateOf(false) }
    val quem = t.rotulo(f.pessoa)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClickLabel = "Corrigir quem falou") { escolhendo = true }, Arrangement.spacedBy(Espaco.e3), Alignment.CenterVertically,
            ) {
                SeloPessoa(f.pessoa)
                Forte(quem, Modifier.weight(1f, fill = false))
                if (l.marcada) Icon(painterResource(Res.drawable.bookmark), "Momento marcado", tint = som)
            }
            if (f.original != null) BotaoIcone(Res.drawable.edit, "Fala revisada. Ver o texto original", { original = true })
            Tempo(f.ini)
        }
        Surface(
            { rolou.ouve(f.ini) }, Modifier.fillMaxWidth().semantics { if (tocando) contentDescription = "Tocando: ${f.texto ?: INAUDIVEL}" },
            shape = RoundedCornerShape(4.dp), color = if (tocando) som.copy(alpha = 0.16f) else Color.Transparent,
        ) {
            Text(
                buildAnnotatedString {
                    val texto = f.texto ?: INAUDIVEL
                    append(texto)
                    for (r in l.achados) addStyle(SpanStyle(c.onTertiaryContainer, background = c.tertiaryContainer), r.first, r.last + 1)
                    for (r in acha(texto, INAUDIVEL)) addStyle(SpanStyle(c.onSurfaceVariant), r.first, r.last + 1)
                },
                Modifier.heightIn(min = 48.dp).padding(vertical = Espaco.e1),
            )
        }
    }
    if (escolhendo) Folha("Quem falou?", { escolhendo = false }) {
        val muda = { p: Int -> corrige(t.corrigeAutor(l.indice, p)); escolhendo = false; rolou.recado("Fala corrigida.") }
        for (p in t.pessoas) Linha({ muda(p.id) }) {
            SeloPessoa(p.id)
            Text(p.rotulo, Modifier.weight(1f))
            if (p.id == f.pessoa) Icon(painterResource(Res.drawable.check), "Autor atual")
        }
        Linha({ muda(t.proxima) }) { Icone(Res.drawable.add, Modifier.size(28.dp)); Text("Outra pessoa") }
    }
    if (original && f.original != null) Folha("Texto original", { original = false }) {
        Text(f.original)
        Escolhas {
            Botao("Manter a revisão", { original = false }, tipo = Tipo.Texto)
            Botao("Voltar ao original", { original = false; corrige(t.copy(falas = t.falas.mapIndexed { i, x -> if (i == l.indice) x.copy(texto = x.original, original = null) else x })) }, tipo = Tipo.Contorno)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.abaPessoas(rolou: Rolou, s: Sessao, t: Transcricao, corrige: (Transcricao) -> Unit) {
    val segundos = t.segundosPorPessoa()
    val total = segundos.values.sum().coerceAtLeast(0.1)
    item("ajuda") { Detalhe(if (t.pessoas.isEmpty()) "O app não separou vozes neste áudio." else "Ouça a amostra, dê nome e junte quem apareceu duas vezes.") }
    items(t.pessoas, { it.id }) { p ->
        val dela = segundos[p.id] ?: 0.0
        val amostra = remember(t, p.id) { t.amostra(p.id) }
        val e by rolou.tocador.estado.collectAsState()
        val tocando = amostra != null && e.sessao == s.id && e.tocando && e.ate == amostra.endInclusive
        val onda by produceState(emptyList<Float>(), s.id, amostra) { amostra?.let { a -> value = withContext(Dispatchers.IO) { rolou.acervo.som(s.id).onda(28, a.start, a.endInclusive) } } }
        var janela by rememberSaveable { mutableStateOf<String?>(null) }
        Cartao {
            Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e3), verticalAlignment = Alignment.CenterVertically) {
                SeloPessoa(p.id)
                Rotulo(p.rotulo, "${duracao(dela)}, ${porcento(dela / total)} da fala")
            }
            if (amostra != null) Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e3), verticalAlignment = Alignment.CenterVertically) {
                if (tocando) BotaoIcone(Res.drawable.pause, "Parar amostra", rolou.tocador::pausa, destaque = true)
                else BotaoIcone(Res.drawable.play_arrow, "Ouvir amostra de ${p.rotulo}", { rolou.ouve(amostra.start, amostra.endInclusive) }, destaque = true)
                Onda(onda, if (tocando) ((e.posicao - amostra.start) / (amostra.endInclusive - amostra.start) * onda.size).toInt() else 0, Modifier.weight(1f))
                Medida(duracao(amostra.endInclusive - amostra.start))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaco.e2), verticalArrangement = Arrangement.spacedBy(Espaco.e2)) {
                Botao("Renomear", { janela = "nome" }, tipo = Tipo.Contorno, icone = Res.drawable.edit)
                if (t.pessoas.size > 1) Botao("Juntar com…", { janela = "junta" }, tipo = Tipo.Contorno, icone = Res.drawable.merge)
            }
        }
        if (janela == "nome") FolhaNome("Quem é ${p.rotulo}?", p.nome.orEmpty(), { janela = null }) { corrige(t.renomeia(p.id, it)) }
        if (janela == "junta") Folha("Juntar ${p.rotulo} com quem?", { janela = null }) {
            Detalhe("As falas passam para a pessoa escolhida.")
            for (outra in t.pessoas) if (outra.id != p.id) Linha({ janela = "${outra.id}" }) { SeloPessoa(outra.id); Text(outra.rotulo) }
        }
        t.pessoas.find { "${it.id}" == janela }?.let { outra ->
            Folha("Juntar ${p.rotulo} com ${outra.rotulo}?", { janela = null }) {
                Text("As falas de ${p.rotulo} passam para ${outra.rotulo}. Para separar de novo, só corrigindo fala por fala.")
                Escolhas {
                    Botao("Manter separadas", { janela = null }, tipo = Tipo.Texto)
                    Botao("Juntar", { janela = null; corrige(t.junta(outra.id, p.id)); rolou.recado("Pessoas juntadas.") })
                }
            }
        }
    }
}
