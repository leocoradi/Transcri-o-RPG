package rolou.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import rolou.Andamento
import rolou.Rolou
import rolou.dados.Etapa
import rolou.dados.Sessao
import rolou.data
import rolou.duracao
import rolou.escolheAudio
import rolou.hms
import rolou.quantos
import rolou.porcento
import rolou.recursos.Res
import rolou.recursos.check
import rolou.recursos.cloud_off
import rolou.recursos.error
import rolou.recursos.mic
import rolou.recursos.upload_file
import rolou.tema.Espaco
import rolou.titulo

@Composable
fun TelaSessoes(rolou: Rolou, nav: Navegacao) {
    val sessoes by rolou.acervo.sessoes.collectAsState()
    val campanhas by rolou.acervo.campanhas.collectAsState()
    val gravacao by rolou.gravacao.collectAsState()
    val andamento by rolou.andamento.collectAsState()
    val importando by rolou.importando.collectAsState()
    val internet by rolou.aparelho.internet.collectAsState()
    // A sessão importada entra na campanha usada por último; dá para trocar depois.
    val importa = escolheAudio { rolou.importa(it, sessoes.firstOrNull()?.campanha.orEmpty()) }
    val grava = { nav.mostra(if (gravacao == null) Tela.Nova else Tela.Gravando) }
    val vazio = sessoes.isEmpty() && importando == null
    val lista = rememberLazyListState()
    // O progresso fica no alto, e quem importou pode estar no meio da lista.
    LaunchedEffect(importando != null) { if (importando != null) lista.scrollToItem(0) }

    Moldura(
        "Sessões",
        // Com a lista vazia o botão grande já está no meio da tela, e com letra grande o nome não cabe ao lado do título.
        acoes = { if (!vazio) if (letraGrande) BotaoIcone(Res.drawable.upload_file, "Importar áudio", importa) else Botao("Importar áudio", importa, tipo = Tipo.Texto, icone = Res.drawable.upload_file) },
        rodape = if (vazio) null else ({
            Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).padding(top = Espaco.e1, bottom = Espaco.e2), horizontalAlignment = Alignment.CenterHorizontally) {
                BotaoDado(Res.drawable.mic, if (gravacao == null) "Gravar sessão" else "Voltar para a gravação", grava)
                Text(if (gravacao == null) "Gravar" else "Gravando", style = MaterialTheme.typography.titleSmall)
            }
        }),
        lista = lista,
    ) {
        if (vazio) {
            item {
                Vazio(Res.drawable.mic, "Nenhuma sessão ainda", "Grave a próxima mesa ou importe um áudio que você já tem.") {
                    Botao("Gravar", grava, tipo = Tipo.Gravar, icone = Res.drawable.mic)
                    Botao("Importar áudio", importa, tipo = Tipo.Contorno)
                }
            }
            return@Moldura
        }
        if (!internet) item { Recado(Res.drawable.cloud_off, "Sem internet", "Gravar e transcrever no aparelho continuam funcionando.") }
        importando?.let { i ->
            item { Cartao { Titulo("Importando ${i.nome}"); Barra(i.fracao, "Importação") } }
        }
        val grupos = sessoes.groupBy { s -> campanhas.find { it.id == s.campanha } }
        for ((campanha, dela) in grupos.entries.sortedBy { it.key == null }) {
            // Sem chave: com ela, a lista no começo se prende ao título, e o aviso que entra em cima fica escondido.
            item { Secao(campanha?.nome ?: "Sem campanha") }
            items(dela, { it.id }) { s -> CartaoSessao(s, andamento.takeIf { it?.sessao == s.id }, Tela.Sessao(s.id) in nav.pilha) { nav.mostra(if (s.etapa == Etapa.Gravando) Tela.Gravando else Tela.Sessao(s.id)) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CartaoSessao(s: Sessao, a: Andamento?, aberta: Boolean, abre: () -> Unit) = Cartao(aoTocar = abre, aberto = aberta) {
    Titulo(s.nome)
    Detalhe(data(s.inicio))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaco.e3)) {
        if (s.segundos > 0) Medida(duracao(s.segundos))
        if (s.pessoas > 0) Medida(quantos(s.pessoas, "pessoa", "pessoas"))
        if (s.marcas.isNotEmpty()) Medida(quantos(s.marcas.size, "momento", "momentos"))
    }
    when {
        s.etapa == Etapa.Gravando -> Etiqueta("Gravando", Res.drawable.mic)
        s.etapa == Etapa.Pronta -> Etiqueta("Transcrita", Res.drawable.check)
        a != null -> {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Detalhe(titulo(a.etapa)); Medida(porcento(a.fracao.toDouble())) }
            Barra(a.fracao, titulo(a.etapa))
        }
        s.processando -> Etiqueta("Na fila")
        s.transcrito > 0 -> Etiqueta("Parou em ${hms(s.transcrito)}", Res.drawable.error, erro = s.aviso != null)
        else -> Etiqueta("Só áudio")
    }
}
