# Guia de uso

Do glossário da campanha ao resumo exportado, na ordem em que uma mesa usa o app. As telas mostram uma sessão de exemplo. Quem ainda não tem o app começa por [Instalar](instalar.md).

## Antes da primeira sessão

1. Abra *Ajustes* e toque em *Baixar modelo*, no Wi-Fi: 1,1 GB no modo Preciso ou 0,7 GB no Rápido.
2. Abra *Campanhas*, toque em *Criar campanha* e dê um nome a ela.
3. Em *Glossário*, inclua os nomes que o transcritor costuma errar: personagens, lugares, magias, itens. O campo aceita vários de uma vez, separados por vírgula.
4. Grave dois minutos com o celular no lugar em que ele vai ficar, e ouça.

> [!TIP]
> Preencha o glossário antes de transcrever. Nome incluído depois não muda o texto que já saiu. Para esse caso existe a [revisão com LLM](llm.md#pedir-a-revisão).

## Gravar

<table>
  <tr>
    <th width="33%">Abra a gravação</th>
    <th width="33%">Avise a mesa</th>
    <th width="33%">Marque os momentos</th>
  </tr>
  <tr>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="imagens/sessoes-escuro.webp">
        <img alt="Tela Sessões, com as sessões da campanha Costa de Ormuã, uma delas transcrevendo em 43%, e o botão Gravar embaixo." src="imagens/sessoes.webp" width="230">
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="imagens/nova-escuro.webp">
        <img alt="Tela Nova gravação, com o lembrete Avise a mesa, a caixa Todo mundo concordou marcada, a campanha, o nome da sessão, o espaço livre e a bateria." src="imagens/nova.webp" width="230">
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="imagens/gravando-escuro.webp">
        <img alt="Tela Gravando, com o relógio em 0:42:18, a onda do som, o aviso de que o último bloco foi salvo e o botão Marcar momento." src="imagens/gravando.webp" width="230">
      </picture>
    </td>
  </tr>
  <tr>
    <td align="center">A lista separa as sessões por campanha e diz em que ponto cada uma está.</td>
    <td align="center"><em>Começar a gravar</em> só funciona depois de marcar <em>Todo mundo concordou</em>.</td>
    <td align="center"><em>Marcar momento</em> guarda a hora, para achar a cena depois.</td>
  </tr>
</table>

Deixe o celular no centro da mesa e apague a tela: a gravação continua, com um aviso fixo nas notificações. No notebook, deixe a tampa aberta e, se der, a tomada ligada. Com a tampa fechada ele dorme, e a gravação é interrompida.

O áudio é salvo a cada minuto. Se o aparelho desligar no meio, a sessão aparece na lista com tudo o que foi salvo até ali.

O botão do centro pausa e continua. *Encerrar* pede confirmação.

| Aviso na tela | Quando aparece | O que fazer |
| :--- | :--- | :--- |
| *Bateria baixa* | 15% ou menos, fora da tomada | Ligar o carregador |
| *Bateria no fim* | 5% ou menos, fora da tomada | Ligar o carregador agora |
| *Pouco espaço* | Cabe menos de meia hora | Liberar espaço. Se ele acabar, a gravação para e o que foi gravado fica salvo |
| *Microfone bloqueado ou em uso* | Ligação, outro app ou bloqueio nos atalhos do Android | Terminar a ligação ou liberar o microfone. Esse trecho fica em silêncio |
| *O microfone só entrega silêncio* | 10 segundos sem som nenhum | Ver se ele está desligado no teclado, no próprio microfone ou nos ajustes do sistema |
| *O microfone parou de responder* | Microfone desconectado ou com erro | Religar o microfone. O app tenta de novo sozinho |

## Importar um áudio

*Importar áudio* fica no alto da lista de sessões. O arquivo vira uma sessão com o mesmo nome, na campanha usada por último. Para mudar, abra a sessão, toque em *Mais opções* e em *Trocar campanha*.

No computador, abriram nos testes os formatos `.m4a`, `.mp3`, `.ogg`, `.opus`, `.flac`, `.wav`, `.wma`, `.aac`, `.amr`, `.3gp` e `.webm`, e o som de vídeos `.mp4`. No celular, o app lê os [formatos que o Android decodifica](https://developer.android.com/media/platform/supported-formats); desses, só o `.m4a` foi testado.

O app não passa sessões de um aparelho para outro. Para transcrever no computador uma mesa gravada com o celular, use o gravador que já vem no celular, copie o arquivo e importe.

## Transcrever

<table>
  <tr>
    <th width="33%">Acompanhe</th>
    <th width="33%">Leia e ouça</th>
    <th width="33%">Busque</th>
  </tr>
  <tr>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="imagens/transcrevendo-escuro.webp">
        <img alt="Sessão O farol apagado transcrevendo em 43%, com o tempo que falta, os passos seguintes e o botão Parar por enquanto." src="imagens/transcrevendo.webp" width="230">
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="imagens/transcricao-escuro.webp">
        <img alt="Transcrição com o nome de quem falou, a hora de cada fala, um momento marcado e um trecho inaudível." src="imagens/transcricao.webp" width="230">
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="imagens/busca-escuro.webp">
        <img alt="Busca pela palavra corda na transcrição, com quatro trechos encontrados e a palavra destacada em cada um." src="imagens/busca.webp" width="230">
      </picture>
    </td>
  </tr>
  <tr>
    <td align="center"><em>Parar por enquanto</em> guarda o que foi feito, e <em>Continuar</em> segue do mesmo ponto.</td>
    <td align="center">Toque no texto para ouvir dali.</td>
    <td align="center">A lupa busca sem ligar para acento nem maiúscula.</td>
  </tr>
</table>

Se o modelo já foi baixado, a transcrição começa sozinha quando você encerra a gravação ou importa um áudio. Sem ele, abra a sessão e toque em *Baixar e transcrever*. A tela pode ficar apagada. Se você começar a gravar outra mesa, a transcrição espera a gravação acabar.

O trecho que o modelo não entendeu aparece como [inaudível]: toque nele para ouvir. *Só momentos marcados* mostra as falas marcadas durante o jogo. O último botão do player marca outros momentos enquanto você ouve.

## Acertar nomes e vozes

<table>
  <tr>
    <th width="33%">Glossário</th>
    <th width="33%">Quem falou</th>
    <th width="33%">Pessoas</th>
  </tr>
  <tr>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="imagens/campanha-escuro.webp">
        <img alt="Tela da campanha Costa de Ormuã, com o glossário: Ormuã, Ilka, Tadeu, Farol de Sarn e Ordem do Sal." src="imagens/campanha.webp" width="230">
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="imagens/quem-falou-escuro.webp">
        <img alt="Pergunta Quem falou?, com a lista Mestre, Bia, Caio, Duda, Pessoa 5 e Outra pessoa." src="imagens/quem-falou.webp" width="230">
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="imagens/pessoas-escuro.webp">
        <img alt="Aba Pessoas, com o tempo de fala, a amostra de voz e os botões Renomear e Juntar com de cada pessoa." src="imagens/pessoas.webp" width="230">
      </picture>
    </td>
  </tr>
  <tr>
    <td align="center">Os nomes valem para todas as sessões da campanha.</td>
    <td align="center">Toque no nome em cima da fala para corrigir só aquela.</td>
    <td align="center">O nome e a junção valem para a sessão inteira.</td>
  </tr>
</table>

O app separa as vozes e dá um número a cada pessoa, o mesmo do início ao fim. Na aba *Pessoas*, ouça a amostra, toque em *Renomear* e escreva o nome. Se alguém apareceu duas vezes, toque em *Juntar com…* e escolha a outra. O app pede confirmação, porque para separar de novo é preciso corrigir fala por fala.

Conte com correções. Nas gravações de teste, 72% a 92% do tempo de fala saiu com a pessoa certa em conversa real, e 61% na mesa simulada com música.

## Resumir e exportar

<table>
  <tr>
    <th width="33%">Resumo básico</th>
    <th width="33%">Resumo narrativo</th>
    <th width="33%">Exportar</th>
  </tr>
  <tr>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="imagens/resumo-basico-escuro.webp">
        <img alt="Resumo básico com os nomes do glossário, quantas vezes cada um foi dito e o tempo de fala de cada pessoa." src="imagens/resumo-basico.webp" width="230">
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="imagens/resumo-narrativo-escuro.webp">
        <img alt="Resumo narrativo com os acontecimentos da sessão em ordem, cada um com a hora." src="imagens/resumo-narrativo.webp" width="230">
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="imagens/exportar-escuro.webp">
        <img alt="Janela Copiar ou exportar, com transcrição e resumo básico marcados e os formatos Markdown, TXT e PDF." src="imagens/exportar.webp" width="230">
      </picture>
    </td>
  </tr>
  <tr>
    <td align="center">Sai no aparelho, junto com a transcrição.</td>
    <td align="center">Usa uma LLM, se você ligar.</td>
    <td align="center">Markdown, TXT ou PDF.</td>
  </tr>
</table>

O resumo básico traz os momentos marcados, os nomes do glossário e quantas vezes cada um foi dito, o tempo de fala por pessoa e a linha do tempo. O narrativo conta os acontecimentos e lista NPCs, lugares e itens, decisões, pontas soltas e a conversa fora do jogo: [Usar uma LLM](llm.md) mostra como ligar. Nos dois, tocar em um item ouve aquele ponto da gravação.

Para levar o texto, toque em *Copiar ou exportar* e marque o que quer. *Copiar texto* serve para colar em outro lugar, e *Exportar arquivo* pergunta onde salvar. O áudio não é exportado.

## No computador

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="imagens/computador-escuro.webp">
    <img alt="Rolou no computador, com a lista de sessões à esquerda e a transcrição da sessão aberta à direita." src="imagens/computador.webp">
  </picture>
</p>

O app do computador faz o mesmo que o do celular. Com a janela larga, a lista e a sessão ficam lado a lado. Ele grava com o microfone padrão do sistema e, no Windows, mantém a tela acesa enquanto grava. O resumo e a revisão podem usar um modelo que roda nele, como o [Qwen4](llm.md#qwen4-no-computador).

## Apagar

Em *Mais opções*, *Apagar sessão* apaga o áudio, as amostras de voz e os textos dela, sem volta. Apagar uma campanha apaga o glossário e mantém as sessões.

## Se algo parar

| O que aparece | O que fazer |
| :--- | :--- |
| *A transcrição parou em* | Tocar em *Continuar*. O que foi feito está salvo |
| *Faltou memória para o modelo de fala* | Fechar outros apps ou escolher *No aparelho, rápido*, em *Ajustes* |
| *Sem internet* | Com o modelo já baixado, gravar e transcrever no aparelho continuam funcionando. Download e envio esperam a conexão |
| *Não deu para importar* | Ver se o arquivo é um áudio e se há espaço livre |
| *Nenhuma fala neste áudio* | Ouvir a gravação. Se ela estiver muda, o microfone não pegou a mesa |
