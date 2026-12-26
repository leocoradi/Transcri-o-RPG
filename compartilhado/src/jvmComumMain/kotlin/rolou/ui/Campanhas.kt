package rolou.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import rolou.Rolou
import rolou.dados.Campanha
import rolou.quantos
import rolou.recursos.Res
import rolou.recursos.add
import rolou.recursos.close
import rolou.recursos.delete
import rolou.recursos.edit
import rolou.recursos.menu_book
import rolou.tema.Espaco

@Composable
fun TelaCampanhas(rolou: Rolou, nav: Navegacao) {
    val campanhas by rolou.acervo.campanhas.collectAsState()
    val sessoes by rolou.acervo.sessoes.collectAsState()
    var criando by rememberSaveable { mutableStateOf(false) }
    Moldura("Campanhas", acoes = { BotaoIcone(Res.drawable.add, "Criar campanha", { criando = true }) }) {
        if (campanhas.isEmpty()) item {
            Vazio(Res.drawable.menu_book, "Nenhuma campanha ainda", "A campanha guarda os nomes próprios que o app usa para acertar a transcrição.") { Botao("Criar campanha", { criando = true }) }
        }
        items(campanhas, { it.id }) { c ->
            Cartao(aoTocar = { nav.mostra(Tela.Campanha(c.id)) }, aberto = nav.topo == Tela.Campanha(c.id)) {
                Titulo(c.nome)
                Detalhe("${quantos(sessoes.count { it.campanha == c.id }, "sessão", "sessões")}, ${quantos(c.glossario.size, "nome", "nomes")} no glossário")
            }
        }
    }
    if (criando) FolhaNome("Nova campanha", "", { criando = false }) { nome ->
        val c = Campanha(nome = nome)
        if (rolou.salva(c)) nav.mostra(Tela.Campanha(c.id))
    }
}

@Composable
fun TelaCampanha(rolou: Rolou, nav: Navegacao, id: String) {
    val campanhas by rolou.acervo.campanhas.collectAsState()
    val c = campanhas.find { it.id == id }
    if (c == null) { LaunchedEffect(id) { nav.volta() }; return }
    var novo by rememberSaveable { mutableStateOf("") }
    var renomeando by rememberSaveable { mutableStateOf(false) }
    var apagando by rememberSaveable { mutableStateOf(false) }
    // Quem cola uma lista separada por vírgulas espera um nome por linha.
    val inclui = {
        val nomes = novo.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (nomes.isNotEmpty() && rolou.salva(c.copy(glossario = (c.glossario + nomes).distinctBy { it.lowercase() }))) novo = ""
    }
    Moldura(
        c.nome, nav::volta,
        acoes = {
            BotaoIcone(Res.drawable.edit, "Renomear campanha", { renomeando = true })
            BotaoIcone(Res.drawable.delete, "Apagar campanha", { apagando = true })
        },
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
                Titulo("Glossário")
                Detalhe("Personagens, lugares, magias e tudo que o transcritor costuma errar. A transcrição e o resumo usam estes nomes.")
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e2), verticalAlignment = Alignment.CenterVertically) {
                Campo(
                    "Nome", novo, { novo = it }, Modifier.weight(1f), exemplo = "Ex.: Ormuã",
                    teclado = KeyboardOptions(KeyboardCapitalization.Words, autoCorrectEnabled = false, imeAction = ImeAction.Done), aoConfirmar = KeyboardActions { inclui() },
                )
                Botao("Incluir", inclui, ligado = novo.isNotBlank())
            }
        }
        items(c.glossario.asReversed(), { it }) { nome ->
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(nome, Modifier.weight(1f))
                    BotaoIcone(Res.drawable.close, "Tirar $nome", { rolou.salva(c.copy(glossario = c.glossario - nome)) })
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
    if (renomeando) FolhaNome("Renomear campanha", c.nome, { renomeando = false }) { rolou.salva(c.copy(nome = it)) }
    if (apagando) Folha("Apagar esta campanha?", { apagando = false }) {
        Text("O glossário é apagado. As sessões continuam, sem campanha.")
        Escolhas {
            Botao("Manter", { apagando = false }, tipo = Tipo.Texto)
            Botao("Apagar campanha", { apagando = false; rolou.apagaCampanha(id) }, tipo = Tipo.Perigo)
        }
    }
}
