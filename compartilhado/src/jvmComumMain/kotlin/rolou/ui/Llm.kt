package rolou.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rolou.PT_BR
import rolou.Rolou
import rolou.dados.Sessao
import rolou.dados.Transcricao
import rolou.dolar
import rolou.llm.Chave
import rolou.llm.Funcao
import rolou.llm.Provedor
import rolou.llm.Situacao
import rolou.llm.Uso
import rolou.porcento
import rolou.recursos.Res
import rolou.recursos.cloud
import rolou.recursos.cloud_off
import rolou.recursos.keyboard_arrow_down
import rolou.tema.Espaco

/** Lê do disco o que a LLM já devolveu para esta sessão, e lê de novo quando um envio termina. null enquanto lê. */
@Composable
fun situacao(rolou: Rolou, s: Sessao, t: Transcricao, f: Funcao): Situacao? {
    val envio by rolou.envios.atual.collectAsState()
    val ajustes by rolou.ajustes.atuais.collectAsState()
    val chaves by rolou.chaves.lista.collectAsState()
    val campanhas by rolou.acervo.campanhas.collectAsState()
    val andando = envio?.let { it.sessao == s.id && it.funcao == f } == true
    var lida by remember(s.id, f, andando) { mutableStateOf<Situacao?>(null) }
    LaunchedEffect(s.id, s.campanha, t, f, andando, ajustes, chaves, campanhas) { lida = withContext(Dispatchers.IO) { rolou.envios.situacao(s.id, f, t) } }
    return lida
}

/** O caminho até a resposta da LLM: ligar, escolher a chave, ver o custo, enviar, acompanhar e continuar de onde parou. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PedidoLlm(rolou: Rolou, s: Sessao, t: Transcricao, f: Funcao, como: Situacao) {
    val ajustes by rolou.ajustes.atuais.collectAsState()
    val chaves by rolou.chaves.lista.collectAsState()
    val internet by rolou.aparelho.internet.collectAsState()
    val envio by rolou.envios.atual.collectAsState()
    val falhas by rolou.envios.falhas.collectAsState()
    var trocando by rememberSaveable { mutableStateOf(false) }
    val resumo = f == Funcao.Resumo
    val uso = remember(ajustes, chaves) { rolou.uso(f) }
    val andando = envio?.takeIf { it.sessao == s.id && it.funcao == f }
    val falha = falhas[s.id to f]
    val comecou = como.feitas.isNotEmpty() || falha != null
    when {
        f !in ajustes.ligadas -> {
            Detalhe(
                if (resumo) "Conta a sessão em ordem, com NPCs, lugares, itens, decisões e pontas soltas. Usa uma LLM, que recebe o texto da transcrição."
                else "Corrige nomes e pontuação. Usa uma LLM, que recebe o texto da transcrição. Você vê cada mudança antes de aceitar.",
            )
            Botao(if (resumo) "Ligar o resumo narrativo" else "Ligar a revisão", { rolou.ajusta { it.copy(ligadas = it.ligadas + f) } }, tipo = Tipo.Contorno)
        }
        andando != null -> {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Forte("${if (resumo) "Resumindo" else "Revisando"} parte ${andando.parte} de ${andando.de}", Modifier.weight(1f))
                Medida(porcento(andando.fracao.toDouble()))
            }
            Barra(andando.fracao, if (resumo) "Resumo narrativo" else "Revisão da transcrição")
            var parando by remember { mutableStateOf(false) }
            Detalhe(if (parando) "Para quando a resposta desta parte chegar, porque ela já foi enviada." else "Pode apagar a tela. Cada parte que volta fica salva.")
            Botao(if (parando) "Parando" else "Parar por enquanto", { parando = true; rolou.envios.para() }, tipo = Tipo.Contorno, ligado = !parando)
        }
        uso == null -> {
            Text(if (chaves.isEmpty()) "Falta a chave de API de um provedor. Ela fica cifrada neste aparelho." else "Falta escolher o provedor.")
            Botao(if (chaves.isEmpty()) "Cadastrar chave" else "Escolher provedor", { trocando = true }, tipo = Tipo.Contorno)
        }
        else -> {
            if (comecou) {
                val total = como.feitas.size + como.faltam
                val fracao = como.feitas.size.toFloat() / total
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Forte("Parou na parte ${como.feitas.size + 1} de $total", Modifier.weight(1f)); Medida(porcento(fracao.toDouble())) }
                Barra(fracao, "Envio interrompido", falha != null)
                Text(listOfNotNull(falha, when (como.feitas.size) { 0 -> null; 1 -> "A parte 1 está salva."; else -> "As ${como.feitas.size} primeiras partes estão salvas." }).joinToString(" "))
            } else Etiqueta("Sai do aparelho", Res.drawable.cloud)
            Text("${if (comecou) "O resto do texto" else "O texto"} vai para ${uso.first.provedor.comArtigo}, com a chave ${uso.first.apelido}. Custo estimado: ${dolar(como.custo ?: 0.0)}.")
            if (!internet) Recado(Res.drawable.cloud_off, "Sem internet", "O envio espera a conexão voltar.")
            else {
                if (envio != null) Detalhe("Outro envio está andando. Espere ele terminar.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaco.e2), verticalArrangement = Arrangement.spacedBy(Espaco.e2)) {
                    Botao(if (comecou) "Continuar" else if (resumo) "Enviar e resumir" else "Enviar e revisar", { rolou.envios.envia(s.id, f, t) }, ligado = envio == null)
                    Botao("Trocar provedor", { trocando = true }, tipo = Tipo.Texto)
                }
            }
        }
    }
    if (trocando) FolhaProvedor(rolou, f) { trocando = false }
}

/** Linha que diz quem faz uma função e abre a troca. */
@Composable
fun LinhaProvedor(rolou: Rolou, f: Funcao) {
    val ajustes by rolou.ajustes.atuais.collectAsState()
    val chaves by rolou.chaves.lista.collectAsState()
    var trocando by rememberSaveable { mutableStateOf(false) }
    val uso = remember(ajustes, chaves) { rolou.uso(f) }
    Linha({ trocando = true }) {
        Rotulo("Provedor e modelo", uso?.let { (c, u) -> "${c.rotulo}, ${u.modelo}" } ?: "Falta escolher", Modifier.weight(1f))
        Icone(Res.drawable.keyboard_arrow_down)
    }
    if (trocando) FolhaProvedor(rolou, f) { trocando = false }
}

private fun preco(v: Double) = "%.2f".format(PT_BR, v)
private fun String.preco() = replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 && it < 1000 }

@Composable
private fun FolhaProvedor(rolou: Rolou, f: Funcao, fecha: () -> Unit) {
    val todas by rolou.chaves.lista.collectAsState()
    val servem = todas.filter { it.provedor.sugere(f) != null }
    // Sem chave que sirva, o primeiro passo é cadastrar uma.
    if (servem.isEmpty()) return FolhaChave(rolou, Provedor.entries.filter { it.sugere(f) != null }, fecha)
    val atual = remember { rolou.uso(f) }
    var chave by rememberSaveable { mutableStateOf(atual?.first?.id ?: servem.first().id) }
    fun sugestao(c: Chave) = c.provedor.sugere(f)!!.let { Uso(c.id, it.modelo, it.entrada, it.saida) }
    val inicio = remember { atual?.second ?: sugestao(servem.first()) }
    var modelo by rememberSaveable { mutableStateOf(inicio.modelo) }
    var entrada by rememberSaveable { mutableStateOf(preco(inicio.entrada)) }
    var saida by rememberSaveable { mutableStateOf(preco(inicio.saida)) }
    Folha("Provedor e modelo", fecha) {
        for (c in servem) Escolher(c.rotulo, chave == c.id, {
            if (chave != c.id) sugestao(c).let { modelo = it.modelo; entrada = preco(it.entrada); saida = preco(it.saida) }
            chave = c.id
        }, "•••• ${c.fim}")
        Campo("Modelo", modelo, { modelo = it }, ajuda = "Nome do modelo, como aparece no site do provedor.")
        val numeros = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        val audio = f == Funcao.Audio
        Campo(if (audio) "Preço" else "Preço de entrada", entrada, { entrada = it }, teclado = numeros, ajuda = if (audio) "US$ por hora de áudio." else "US$ por milhão de tokens enviados.", erro = if (entrada.preco() == null) "Escreva um número, como 0,27." else null)
        if (!audio) Campo("Preço de saída", saida, { saida = it }, teclado = numeros, ajuda = "US$ por milhão de tokens recebidos.", erro = if (saida.preco() == null) "Escreva um número, como 7,50." else null)
        Detalhe("O preço só entra na conta do custo estimado. Os sugeridos são de dezembro de 2026: confira no site do provedor.")
        Escolhas {
            Botao("Cancelar", fecha, tipo = Tipo.Texto)
            Botao("Usar", {
                val u = Uso(chave, modelo.trim(), entrada.preco()!!, saida.preco()!!)
                if (rolou.ajusta { it.copy(usos = it.usos + (f to u)) }) rolou.recado("Provedor trocado.")
                fecha()
            }, ligado = modelo.isNotBlank() && entrada.preco() != null && saida.preco() != null)
        }
    }
}

@Composable
fun FolhaChave(rolou: Rolou, provedores: List<Provedor> = Provedor.entries, fecha: () -> Unit) = Folha("Cadastrar chave", fecha) {
    val escopo = rememberCoroutineScope()
    var provedor by rememberSaveable { mutableStateOf(provedores.first()) }
    var apelido by rememberSaveable { mutableStateOf("Pessoal") }
    // Fora do rememberSaveable, que o Android grava em disco sem cifrar.
    var segredo by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf<String?>(null) }
    var testando by remember { mutableStateOf(false) }
    Seletor("Provedor", provedores, provedor, { it.nome }, { provedor = it; erro = null }, if (provedores.size < Provedor.entries.size) "Os que transcrevem áudio." else null)
    Campo("Apelido", apelido, { apelido = it }, ajuda = "Serve para diferenciar duas chaves do mesmo provedor.")
    Campo("Chave de API", segredo, { segredo = it.trim(); erro = null }, ajuda = "Fica cifrada neste aparelho.", exemplo = "Cole a chave aqui", erro = erro, secreto = true)
    Escolhas {
        Botao("Cancelar", fecha, tipo = Tipo.Texto)
        Botao(if (testando) "Testando a chave" else "Salvar chave", {
            testando = true
            escopo.launch {
                erro = rolou.cadastra(provedor, apelido.trim(), segredo)
                testando = false
                if (erro == null) fecha()
            }
        }, ligado = !testando && apelido.isNotBlank() && segredo.isNotEmpty())
    }
}
