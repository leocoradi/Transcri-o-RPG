package rolou.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import rolou.Rolou
import rolou.dados.Sessao
import rolou.dados.Transcricao
import rolou.exporta.partes
import rolou.exporta.txt
import rolou.duracao
import rolou.hms
import rolou.quantos
import rolou.porcento
import rolou.recursos.Res
import rolou.recursos.content_copy
import rolou.resumo.Momento
import rolou.resumo.NomeCitado
import rolou.resumo.resumoBasico
import rolou.tema.Espaco
import rolou.tema.LocalCoresRolou

fun LazyListScope.abaResumo(rolou: Rolou, s: Sessao, t: Transcricao) {
    item("basico") { Basico(rolou, s, t) }
}

@Composable
private fun Basico(rolou: Rolou, s: Sessao, t: Transcricao) {
    val campanhas by rolou.acervo.campanhas.collectAsState()
    val r = remember(s, t, campanhas) { resumoBasico(s, t, rolou.glossario(s.id)) }
    val copia = copiador(rolou)
    val ouve = { em: Double -> rolou.ouve(em) }
    Cartao {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Titulo("Resumo básico", Modifier.weight(1f))
            BotaoIcone(Res.drawable.content_copy, "Copiar resumo básico", { copia("Resumo básico copiado.") { rolou.documento(s, partes(r, t)).txt() } })
        }
        Etiqueta("Feito no aparelho")
        Forte("Momentos marcados")
        if (r.momentos.isEmpty()) Detalhe("Nenhum. Marque durante a gravação ou enquanto ouve.")
        Column { for (m in r.momentos) LinhaDeTempo(m, ouve) }
        HorizontalDivider()
        Forte("Nomes do glossário")
        if (r.nomes.isEmpty()) Detalhe("Nenhum nome da campanha apareceu. Confira o glossário em Campanhas.")
        Column { for (n in r.nomes) Citacoes(n, ouve) }
        HorizontalDivider()
        Forte("Tempo de fala")
        for (p in r.participacao) Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e3), verticalAlignment = Alignment.CenterVertically) {
            SeloPessoa(p.pessoa)
            Column(Modifier.weight(1f), Arrangement.spacedBy(Espaco.e1)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text(t.rotulo(p.pessoa), Modifier.weight(1f)); Medida("${porcento(p.fracao)}, ${duracao(p.segundos)}") }
                val cores = LocalCoresRolou.current.pessoas
                Box(Modifier.fillMaxWidth().height(8.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.extraSmall)) {
                    Box(Modifier.fillMaxWidth(p.fracao.toFloat()).fillMaxHeight().background(p.pessoa?.let { cores[(it - 1).mod(cores.size)] } ?: MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraSmall))
                }
            }
        }
        HorizontalDivider()
        Forte("Linha do tempo")
        Column { for (m in r.linhaDoTempo) LinhaDeTempo(m, ouve) }
    }
}

/** Tocar na linha ouve a sessão a partir daquele ponto. */
@Composable
fun LinhaDeTempo(m: Momento, ouve: (Double) -> Unit) = Linha({ ouve(m.em) }) { Tempo(m.em, Modifier.alignByBaseline()); Text(m.texto, Modifier.weight(1f).alignByBaseline()) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Citacoes(n: NomeCitado, ouve: (Double) -> Unit) {
    var todas by rememberSaveable(n.nome) { mutableStateOf(false) }
    Column {
        Linha({ if (n.em.size == 1) ouve(n.em.first()) else todas = !todas }) {
            Tempo(n.em.first())
            Text("${n.nome}, ${quantos(n.em.size, "vez", "vezes")}", Modifier.weight(1f))
            if (n.em.size > 1) Medida(if (todas) "Fechar" else "Ver todas")
        }
        if (todas) FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaco.e1)) { for (em in n.em.distinct()) Botao(hms(em), { ouve(em) }, tipo = Tipo.Texto) }
    }
}
