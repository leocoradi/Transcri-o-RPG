package rolou.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rolou.Rolou
import rolou.dados.Sessao
import rolou.hmsFalado
import rolou.recursos.Res
import rolou.recursos.bookmark_add
import rolou.recursos.forward_10
import rolou.recursos.pause
import rolou.recursos.play_arrow
import rolou.recursos.replay_10
import rolou.tema.Espaco

private const val PONTOS = 48

/** Barra de baixo da sessão: posição, voltar 10 s, tocar, avançar 10 s e marcar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Reprodutor(rolou: Rolou, s: Sessao) {
    val t by rolou.tocador.estado.collectAsState()
    val gravacao by rolou.gravacao.collectAsState()
    val onda by produceState(emptyList<Float>(), s.id, s.segundos) {
        value = withContext(Dispatchers.IO) { rolou.acervo.som(s.id).let { som -> rolou.tocador.abre(s.id, som); som.onda(PONTOS) } }
    }
    var arrastando by remember { mutableStateOf<Float?>(null) }
    val total = s.segundos.toFloat().coerceAtLeast(0.1f)
    val posicao = arrastando ?: if (t.sessao == s.id) t.posicao.toFloat().coerceIn(0f, total) else 0f
    // Tocar enquanto grava poria o som da sessão velha dentro da nova.
    val pode = gravacao == null && t.sessao == s.id
    Rodape {
        Column(verticalArrangement = Arrangement.spacedBy(Espaco.e1)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Espaco.e3), verticalAlignment = Alignment.CenterVertically) {
                Tempo(posicao.toDouble())
                Slider(
                    posicao, { arrastando = it }, Modifier.weight(1f).semantics { contentDescription = "Posição no áudio"; stateDescription = "${hmsFalado(posicao.toDouble())} de ${hmsFalado(s.segundos)}" },
                    pode, onValueChangeFinished = { arrastando?.let { rolou.tocador.vaiPara(it.toDouble()) }; arrastando = null }, valueRange = 0f..total,
                    thumb = { Box(Modifier.size(4.dp, 48.dp).background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall)) },
                    track = { Onda(onda, (posicao / total * onda.size).toInt()) },
                )
                Tempo(s.segundos)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                BotaoIcone(Res.drawable.replay_10, "Voltar 10 segundos", { rolou.tocador.vaiPara(t.posicao - 10) }, ligado = pode)
                if (t.tocando) BotaoIcone(Res.drawable.pause, "Pausar", rolou.tocador::pausa, destaque = true)
                else BotaoIcone(Res.drawable.play_arrow, "Tocar", { rolou.tocador.toca() }, destaque = true, ligado = pode)
                BotaoIcone(Res.drawable.forward_10, "Avançar 10 segundos", { rolou.tocador.vaiPara(t.posicao + 10) }, ligado = pode)
                BotaoIcone(Res.drawable.bookmark_add, "Marcar momento", { rolou.marca(s.id, t.posicao) }, ligado = pode)
            }
        }
    }
}
