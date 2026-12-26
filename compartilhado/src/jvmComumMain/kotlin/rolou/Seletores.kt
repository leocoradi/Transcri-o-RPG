package rolou

import androidx.compose.runtime.Composable

/** Abre o seletor de arquivos do sistema para escolher um áudio. */
@Composable
expect fun escolheAudio(escolheu: (AudioExterno) -> Unit): () -> Unit

/** Pede para onde salvar e escreve o arquivo. A resposta é false se a escrita falhou; desistir não responde nada. */
@Composable
expect fun salvaArquivo(salvou: (Boolean) -> Unit): (nome: String, tipo: String, conteudo: ByteArray) -> Unit

/** Roda [comeca] depois que o sistema deixar usar o microfone; [negou] se a pessoa ou o sistema recusar. */
@Composable
expect fun comMicrofone(negou: () -> Unit, comeca: () -> Unit): () -> Unit
