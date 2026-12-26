package rolou.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import rolou.Rolou
import rolou.dados.Etapa
import rolou.dados.Motor
import rolou.porcento
import rolou.recursos.Res
import rolou.recursos.check
import rolou.recursos.cloud_off
import rolou.recursos.download
import rolou.tamanho

@Composable
fun TelaAjustes(rolou: Rolou) {
    val a by rolou.ajustes.atuais.collectAsState()
    val internet by rolou.aparelho.internet.collectAsState()
    val andamento by rolou.andamento.collectAsState()
    Moldura("Ajustes") {
        item { Secao("Transcrição e vozes") }
        item {
            Cartao(Modifier.selectableGroup()) {
                val escolhe = { m: Motor -> rolou.ajusta { it.copy(motor = m) } }
                Escolher("No aparelho, preciso", a.motor == Motor.Preciso, { escolhe(Motor.Preciso) }, "Acerta mais e usa os nomes do glossário enquanto ouve. Pede cerca de 3 GB de memória livre.")
                Escolher("No aparelho, rápido", a.motor == Motor.Rapido, { escolhe(Motor.Rapido) }, "Termina antes e gasta menos bateria, com mais palavras erradas.")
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
        item { Secao("Sobre") }
        item {
            Detalhe("Os modelos de fala rodam no aparelho: Whisper, da OpenAI (MIT); Parakeet v3, da NVIDIA (CC BY 4.0); pyannote (MIT), 3D-Speaker (Apache 2.0) e Silero (MIT).")
        }
    }
}
