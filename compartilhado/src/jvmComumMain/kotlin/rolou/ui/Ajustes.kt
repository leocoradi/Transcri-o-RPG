package rolou.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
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
import rolou.Rolou
import rolou.dados.Etapa
import rolou.dados.Motor
import rolou.llm.Funcao
import rolou.llm.LOCAL
import rolou.porcento
import rolou.recursos.Res
import rolou.recursos.add
import rolou.recursos.check
import rolou.recursos.cloud_off
import rolou.recursos.delete
import rolou.recursos.download
import rolou.recursos.error
import rolou.recursos.key
import rolou.tamanho
import rolou.tema.Espaco

@Composable
fun TelaAjustes(rolou: Rolou) {
    val a by rolou.ajustes.atuais.collectAsState()
    val internet by rolou.aparelho.internet.collectAsState()
    val andamento by rolou.andamento.collectAsState()
    val chaves by rolou.chaves.lista.collectAsState()
    val fechado by rolou.chaves.fechado.collectAsState()
    var cadastrando by rememberSaveable { mutableStateOf(false) }
    var apagando by rememberSaveable { mutableStateOf<String?>(null) }
    Moldura("Ajustes") {
        item { Secao("Transcrição e vozes") }
        item {
            Cartao(Modifier.selectableGroup()) {
                val escolhe = { m: Motor -> rolou.ajusta { it.copy(motor = m) } }
                Escolher("No aparelho, preciso", a.motor == Motor.Preciso, { escolhe(Motor.Preciso) }, "Acerta mais e usa os nomes do glossário enquanto ouve. Pede cerca de 2,5 GB de memória livre.")
                Escolher("No aparelho, rápido", a.motor == Motor.Rapido, { escolhe(Motor.Rapido) }, "Termina antes e gasta menos bateria, mas erra mais nomes. Pede cerca de 1,9 GB de memória livre.")
                Escolher("Por API", a.motor == Motor.Api, { escolhe(Motor.Api) }, "O áudio sai do aparelho para o provedor escolhido. As vozes continuam separadas no aparelho.")
                if (a.motor == Motor.Api) LinhaProvedor(rolou, Funcao.Audio)
                val baixando = andamento?.takeIf { it.etapa == Etapa.Baixando }
                val falta = rolou.faltaBaixar(a)
                when {
                    baixando != null -> {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Detalhe("${tamanho(baixando.feito.toLong())} de ${tamanho(baixando.total.toLong())}"); Medida(porcento(baixando.fracao.toDouble())) }
                        Barra(baixando.fracao, "Download do modelo de fala")
                        if (baixando.sessao == null) Botao("Parar por enquanto", rolou::paraDownload, tipo = Tipo.Contorno)
                    }
                    falta == 0L -> Etiqueta("Modelo baixado", Res.drawable.check)
                    !internet -> Recado(Res.drawable.cloud_off, "Sem internet", "O modelo de fala (${tamanho(falta)}) espera a conexão voltar para ser baixado.")
                    else -> Botao("Baixar modelo: ${tamanho(falta)}", rolou::baixaModelo, tipo = Tipo.Contorno, icone = Res.drawable.download)
                }
            }
        }
        item { Secao("LLM") }
        item {
            Cartao {
                for (f in listOf(Funcao.Resumo, Funcao.Revisao)) {
                    val ligada = f in a.ligadas
                    val uso = remember(a, chaves) { rolou.uso(f) }
                    if (f == Funcao.Revisao) HorizontalDivider()
                    Interruptor(
                        if (f == Funcao.Resumo) "Resumo narrativo" else "Revisão da transcrição",
                        when {
                            !ligada -> if (f == Funcao.Resumo) "Desligado. Fica só o resumo básico." else "Desligada. Corrige nomes e pontuação quando ligada."
                            uso == null -> "Ligado, mas falta escolher o provedor."
                            uso.first == LOCAL -> "Usa o modelo ${uso.second.modelo} neste computador, quando você pedir. O texto não sai daqui."
                            else -> "Envia o texto para ${uso.first.provedor.comArtigo}, com a chave ${uso.first.apelido}, quando você pedir."
                        },
                        ligada, { rolou.ajusta { x -> x.copy(ligadas = if (it) x.ligadas + f else x.ligadas - f) } },
                    )
                    if (ligada) LinhaProvedor(rolou, f)
                }
            }
        }
        item { Secao("Chaves de API") }
        if (fechado) item { Recado(Res.drawable.error, "Não deu para abrir o cofre de chaves", "Cadastre as chaves de novo. Suas sessões não foram afetadas.", erro = true) }
        item {
            Cartao {
                if (chaves.isEmpty()) Rotulo("Nenhuma chave cadastrada", "O app funciona sem chave: transcrição, vozes e resumo básico rodam no aparelho.")
                for (c in chaves) Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e3), verticalAlignment = Alignment.CenterVertically) {
                    Icone(Res.drawable.key)
                    Rotulo(c.provedor.nome, "${c.apelido}, •••• ${c.fim}", Modifier.weight(1f))
                    BotaoIcone(Res.drawable.delete, "Apagar chave ${c.apelido}, ${c.provedor.nome}", { apagando = c.id })
                }
                Botao("Cadastrar chave", { cadastrando = true }, tipo = Tipo.Contorno, icone = Res.drawable.add)
            }
        }
        item { Detalhe("As chaves ficam cifradas neste aparelho.") }
        item { Secao("Sobre") }
        item {
            Detalhe("Os modelos de fala rodam no aparelho: Whisper, da OpenAI (MIT); Parakeet v3, da NVIDIA (CC BY 4.0); pyannote (MIT), 3D-Speaker (Apache 2.0) e Silero (MIT).")
        }
    }
    if (cadastrando) FolhaChave(rolou) { cadastrando = false }
    chaves.find { it.id == apagando }?.let { c ->
        Folha("Apagar esta chave?", { apagando = null }) {
            Text("A chave ${c.apelido}, ${c.provedor.nome}, sai deste aparelho. Ela continua valendo até você apagar também no site do provedor.")
            Escolhas {
                Botao("Manter", { apagando = null }, tipo = Tipo.Texto)
                Botao("Apagar chave", { apagando = null; rolou.apagaChave(c.id) }, tipo = Tipo.Perigo)
            }
        }
    }
}
