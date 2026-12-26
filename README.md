<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="marca/logo/rolou-negativo.svg">
    <img alt="Rolou" src="marca/logo/rolou-principal.svg" width="280">
  </picture>
</h1>

<p align="center">
  Grava, transcreve e resume sessões de RPG de mesa em português.<br>
  Para mesas presenciais, com um celular no centro. Android, Windows, macOS e Linux.
</p>

<p align="center">
  <a href="https://github.com/leocoradi/Transcri-o-RPG/releases"><b>Baixar</b></a> ·
  <a href="docs/instalar.md">Instalar</a> ·
  <a href="docs/guia.md">Guia de uso</a> ·
  <a href="docs/llm.md">Usar uma LLM</a> ·
  <a href="docs/privacidade.md">Privacidade</a> ·
  <a href="docs/desenvolver.md">Montar o app</a>
</p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/imagens/capa-escuro.webp">
    <img alt="O Rolou em um celular, gravando há 42 minutos, e em um computador, com a transcrição de uma sessão de 3 h 42 min aberta na fala que está tocando." src="docs/imagens/capa.webp">
  </picture>
</p>

A transcrição e a separação das vozes rodam no próprio aparelho, sem conta e sem chave de API. Texto ou áudio só sai dele se você ligar um provedor em *Ajustes*.

## Como funciona

<table>
  <tr>
    <th width="33%">Gravar</th>
    <th width="33%">Ler e ouvir</th>
    <th width="33%">Resumir</th>
  </tr>
  <tr>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="docs/imagens/gravando-escuro.webp">
        <img alt="Tela Gravando, com o relógio em 0:42:18, a onda do som, o aviso de que o último bloco foi salvo e o botão Marcar momento." src="docs/imagens/gravando.webp" width="230">
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="docs/imagens/transcricao-escuro.webp">
        <img alt="Transcrição com o nome de quem falou, a hora de cada fala, um momento marcado e um trecho inaudível." src="docs/imagens/transcricao.webp" width="230">
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="docs/imagens/resumo-basico-escuro.webp">
        <img alt="Resumo básico com os nomes do glossário, quantas vezes cada um foi dito e o tempo de fala de cada pessoa." src="docs/imagens/resumo-basico.webp" width="230">
      </picture>
    </td>
  </tr>
  <tr>
    <td align="center">Avise a mesa, deixe o celular no centro e apague a tela.</td>
    <td align="center">Cada fala traz a hora e quem falou. Toque nela para ouvir.</td>
    <td align="center">O resumo básico sai no aparelho. O narrativo usa uma LLM.</td>
  </tr>
</table>

## O que o app faz

- **Grava sem limite de tempo.** Avisa quando a bateria ou o espaço estão acabando e quando uma ligação toma o microfone. Se o celular desligar no meio, perde no máximo o último minuto.
- **Importa áudio** gravado em outro aparelho, pelo botão *Importar áudio*.
- **Transcreve com a hora de cada fala.** O trecho que o modelo não entendeu aparece como [inaudível].
- **Separa as vozes** e mantém a mesma numeração do início ao fim. Você ouve uma amostra de cada pessoa, dá nome, junta quem apareceu duas vezes e corrige quem falou.
- **Usa um glossário por campanha,** com personagens, lugares e magias, para acertar nomes inventados.
- **Busca no texto** e filtra os momentos que você marcou durante o jogo.
- **Resume.** O resumo básico traz momentos marcados, nomes citados, tempo de fala e linha do tempo. O narrativo conta a história, com NPCs, lugares, decisões e pontas soltas.
- **Copia e exporta** em Markdown, TXT e PDF.

## Baixar

Os arquivos ficam nas [versões publicadas](https://github.com/leocoradi/Transcri-o-RPG/releases). O app não está em loja nenhuma.

| Sistema | Arquivo | Precisa de |
| :--- | :--- | :--- |
| Celular Android | `.apk`, 68 MB | Android 8 ou mais novo |
| Windows | `windows.zip`, 175 MB | Windows 10 ou 11 de 64 bits |
| Ubuntu | `linux.deb`, 157 MB | Ubuntu 24.04 ou mais novo |
| macOS e outros Linux | [montar do código](docs/desenvolver.md#montar-o-app-do-computador) | JDK 21 |

Na primeira transcrição o app baixa os modelos de fala: 1,1 GB no modo Preciso ou 0,7 GB no Rápido. O [passo a passo](docs/instalar.md) explica os avisos que o Android e o Windows mostram ao instalar.

## O que sai do aparelho

```mermaid
flowchart LR
    subgraph aparelho["No seu celular ou computador"]
        audio["Áudio"] --> texto["Transcrição<br>com as vozes"] --> basico["Resumo básico"]
    end
    texto -. "só se você ligar" .-> llm["Provedor de LLM<br>que você escolher"]
    classDef fica fill:#223F86,stroke:#9DB7F5,color:#fff
    classDef sai fill:#FFBE3D,stroke:#B36A00,color:#10182B
    class audio,texto,basico fica
    class llm sai
    style aparelho fill:transparent,stroke:#7C8AA5
```

Sem provedor ligado, a internet serve só para baixar os modelos de fala. As chaves de API ficam cifradas, e o app não manda dados de uso. A página de [privacidade](docs/privacidade.md) lista cada servidor, o que vai para ele e quando.

## Acerto da transcrição

| Medida | Preciso | Rápido |
| :--- | :--- | :--- |
| Fatos com o sentido inteiro, em 20 minutos de conversa real | 139 de 160 (87%) | 134 de 160 (84%) |
| Nomes inventados certos, com o glossário | 105 de 122 (86%) | 82 de 122 (67%) |
| Velocidade em um computador de 4 núcleos | 3,1 vezes o tempo do áudio | 13,9 a 18,7 vezes |
| Memória no pico, no app do computador | 2,5 GB | 1,9 GB |

Em uma mesa simulada com seis vozes, eco e falas sobrepostas, o modo Preciso manteve inteiras 61 de 112 falas (54%). Com música de fundo, 26 (23%). O [teste técnico](docs/fase-3-teste-tecnico.md) mostra as gravações, o método e os limites.

## O que falta testar

A versão 0.2.1 é um pré-lançamento. Passou pelos testes automáticos, por Androids virtuais (8, 14 e 16), por uma máquina Linux e por um simulador de Windows. Falta passar por:

- um celular de verdade, que vai dizer tempo, bateria, aquecimento e memória;
- TalkBack e os leitores de tela do computador;
- Windows e macOS em máquinas reais;
- os provedores de LLM com chave de verdade: os custos mostrados são estimativas;
- o modelo `qwen4`, que pede mais memória do que a máquina de teste tem.

Antes de confiar nele uma sessão importante, grave alguns minutos e ouça.

## Documentação

| Página | O que tem |
| :--- | :--- |
| [Instalar](docs/instalar.md) | Passo a passo em cada sistema, modelos de fala, atualização e onde ficam as sessões |
| [Guia de uso](docs/guia.md) | Da campanha à exportação, com as telas |
| [Usar uma LLM](docs/llm.md) | Provedores, custos, planos grátis e o Qwen4 no computador |
| [Privacidade](docs/privacidade.md) | O que fica, o que sai, para onde e como apagar |
| [Montar e mudar o app](docs/desenvolver.md) | Compilar, assinar, testar e achar cada parte do código |
| [Teste técnico da transcrição](docs/fase-3-teste-tecnico.md) | Acerto, nomes, vozes, tempo e memória, com as tabelas completas |

As bibliotecas, os modelos de fala e a fonte têm licenças próprias, listadas em [LICENCAS.md](LICENCAS.md). As telas desta página mostram uma sessão de exemplo.
