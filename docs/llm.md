# Usar uma LLM

Duas funções do Rolou usam uma LLM: o resumo narrativo e a revisão da transcrição. As duas vêm desligadas. Gravar, transcrever, separar as vozes e gerar o resumo básico funcionam sem elas e sem chave de API.

<table>
  <tr>
    <th width="33%">Veja o custo</th>
    <th width="33%">Leia o resumo</th>
    <th width="33%">Aceite a revisão</th>
  </tr>
  <tr>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="imagens/custo-escuro.webp">
        <img alt="Aba Resumo antes do envio, com o provedor que vai receber o texto, o custo estimado de 42 centavos de dólar e o botão Enviar e resumir." src="imagens/custo.webp" width="230">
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
        <source media="(prefers-color-scheme: dark)" srcset="imagens/revisao-escuro.webp">
        <img alt="Revisão da transcrição, com o nome errado riscado, o nome certo sublinhado e uma caixa para aceitar cada mudança." src="imagens/revisao.webp" width="230">
      </picture>
    </td>
  </tr>
  <tr>
    <td align="center">Antes de enviar, o app diz para onde o texto vai e quanto deve custar.</td>
    <td align="center">Cada item traz a hora. Toque para ouvir aquele ponto.</td>
    <td align="center">Você escolhe mudança por mudança, e o original continua guardado.</td>
  </tr>
</table>

## Cadastrar uma chave

1. Crie a chave no site de um dos [provedores](#provedores-e-custos).
2. No Rolou, abra *Ajustes* e toque em *Cadastrar chave*.
3. Escolha o provedor, dê um apelido, cole a chave e toque em *Salvar chave*. O app testa com o provedor e guarda cifrada.

A primeira chave passa a valer para as funções que aquele provedor atende, com um modelo sugerido. Dá para cadastrar outras, inclusive do mesmo provedor, e trocar a chave, o modelo e o preço de cada função em *Provedor e modelo*.

## Pedir o resumo narrativo

1. Abra uma sessão transcrita e toque em *Resumo*.
2. Toque em *Ligar o resumo narrativo*.
3. Confira o destino e o *Custo estimado* e toque em *Enviar e resumir*.

## Pedir a revisão

1. Na sessão, toque em *Mais opções* e em *Revisar com LLM*.
2. Toque em *Ligar a revisão* e em *Enviar e revisar*.
3. Desmarque as mudanças que não quiser e confirme. *Manter original* descarta todas.

A revisão mexe só em nomes e pontuação. O app descarta as outras trocas que a LLM sugerir.

## Quando o envio para

Sessão longa vai em partes. Se a internet cair ou a cota acabar, as partes que voltaram ficam salvas, e *Continuar* envia o que falta. O app nunca troca de provedor sozinho.

## Provedores e custos

Valores de uma sessão de 4 horas:

| Provedor | Onde criar a chave | Resumo | Revisão | Transcrição por API |
| :--- | :--- | :--- | :--- | :--- |
| OpenAI | [passo a passo](https://help.openai.com/en/articles/4936850-where-do-i-find-my-openai-api-key) | US$ 0,51 | US$ 0,78 | US$ 1,08 |
| Anthropic | [platform.claude.com](https://platform.claude.com/keys/api-keys) | US$ 1,03 | US$ 1,55 | não tem no app |
| Google | [aistudio.google.com](https://aistudio.google.com/apikey) | US$ 0,38 | US$ 0,58 | não tem no app |
| Groq | [console.groq.com](https://console.groq.com/keys) | US$ 0,05 | US$ 0,07 | US$ 0,16 |
| NVIDIA | [build.nvidia.com](https://build.nvidia.com) | grátis, para teste | grátis, para teste | não tem no app |
| Neste computador | sem chave | sem custo | sem custo | não tem no app |

É a estimativa do próprio app, com o modelo que ele sugere em cada provedor, os preços de dezembro de 2026 e 62.800 letras por hora de conversa. Nenhuma cobrança real foi conferida.

### Acesso grátis

- **Groq:** o limite é de [200 mil tokens por dia](https://console.groq.com/docs/rate-limits). Em uma simulação com ele, o resumo de uma sessão de 2 horas cabe em um dia, e o de uma de 4 horas leva dois. O app para na cota e continua de onde parou.
- **Google:** no plano grátis, ele usa o texto para melhorar os produtos dele, e revisores humanos podem ler ([termos](https://ai.google.dev/gemini-api/terms)).
- **NVIDIA:** o acesso é para teste. Pelos [termos](https://assets.ngc.nvidia.com/products/api-catalog/legal/NVIDIA%20API%20Trial%20Terms%20of%20Service.pdf), ela guarda o texto por 30 dias, pode usar para melhorar os modelos dela e pede que não haja dados pessoais.
- **Neste computador:** o modelo roda na sua máquina, sem limite e sem envio. Veja a seção seguinte.

## Qwen4 no computador

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="imagens/modelo-local-escuro.webp">
    <img alt="Janela Provedor e modelo no computador, com a opção Neste computador marcada e o modelo qwen4." src="imagens/modelo-local.webp">
  </picture>
</p>

No app do computador, o resumo e a revisão podem usar um modelo que roda nele, pelo Ollama. O texto não sai da máquina, e não há chave nem custo.

1. Instale o [Ollama](https://ollama.com/download).
2. No terminal, baixe o modelo, de 37 GB: `ollama pull qwen4`
3. No Rolou, abra uma sessão transcrita e toque em *Resumo* e em *Ligar o resumo narrativo*.
4. Toque em *Escolher provedor*, marque *Neste computador* e toque em *Usar*. Se você já tem uma chave cadastrada, o botão é *Trocar provedor*.
5. Toque em *Resumir*.

O `qwen4` pede cerca de 24 GB de memória livre. Com 16 GB, baixe o `qwen3.5`, de 6,6 GB, e escreva esse nome no campo *Modelo*.

> [!NOTE]
> O Ollama também oferece modelos que rodam nos servidores dele, com nome terminado em `cloud`. O Rolou recusa esses. O próprio Ollama consulta ollama.com para ver que modelos existem, sem mandar o seu texto; a variável de ambiente `OLLAMA_NO_CLOUD=1` desliga a consulta.

Este caminho foi testado no Linux com o Qwen3.5 de 4 bilhões de parâmetros. Sem placa de vídeo, ele escreveu cerca de 5 tokens por segundo e levou 8 min 50 s para resumir 8 minutos de sessão. O `qwen4` ainda não rodou com o app, porque a máquina de teste tem 16 GB.

## O que vai para o provedor

No resumo e na revisão vão o texto da transcrição e os nomes do glossário. As pessoas vão como Pessoa 1, Pessoa 2: os nomes que você deu a elas ficam no aparelho. O que foi dito em voz alta vai junto, inclusive nomes de verdade.

No modo *Por API* vão o áudio e o glossário. A separação das vozes continua no aparelho.

A página de [privacidade](privacidade.md) mostra o que cada provedor guarda.
