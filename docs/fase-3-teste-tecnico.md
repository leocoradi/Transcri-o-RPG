# Fase 3: teste técnico da transcrição

Medido em 26 de dezembro de 2026.

## Resposta

O modo **Preciso** (Whisper turbo, no aparelho) fica como padrão. Em 20 minutos de conversa real em português ele manteve inteiros 139 de 160 fatos (87%), perdeu 4 e não inventou nenhum. Com o glossário da campanha, acertou 48 de 58 nomes inventados.

O modo **Rápido** (Parakeet v3, no aparelho) manteve 134 dos mesmos 160 fatos (84%), diferença que a amostra não separa do acaso (teste de McNemar, p = 0,42). Ele termina entre 4 e 6 vezes antes e pede menos memória, mas acerta 38 dos 58 nomes. Serve para celular mais simples ou com pouca bateria.

As **APIs** estão prontas no app e não foram medidas, porque não há chave cadastrada. O preço vai de US$ 0,16 a US$ 1,08 por sessão de 4 horas.

A mesa simulada, com seis vozes, eco e falas sobrepostas, ficou abaixo da meta, e com música piorou muito. O resultado na sua mesa deve cair entre os dois, então a gravação real decide.

## Meta mínima proposta

O critério é o sentido mantido: quem fez o quê, nomes, números e negações. Palavra trocada que não muda o sentido não conta. A conferência é feita em 10 minutos de uma sessão sua, gravados com o celular no centro da mesa.

| O que se confere | Meta mínima | Preciso | Rápido |
| --- | --- | --- | --- |
| Fatos inteiros | 80% | 87% (139 de 160) | 84% (134 de 160) |
| Fatos inteiros ou pela metade | 95% | 97,5% (156 de 160) | 95,6% (153 de 160) |
| Fatos com o sentido trocado | até 5% | 5,0% (8 de 160) | 6,9% (11 de 160) |
| Fatos inventados | nenhum | nenhum | nenhum |
| Nomes do glossário certos | 80% | 83% (48 de 58) | 66% (38 de 58) |
| Tempo de fala com a pessoa certa | 80% | 72% a 92%, conforme a conversa | igual: o motor de vozes é o mesmo |

Como ler: o Preciso passa em conversa real, no limite nas trocas de sentido. As vozes passam em três das quatro conversas; na quarta, o app encontrou duas das três pessoas. Juntar pessoas e corrigir a autoria de uma fala, no app, resolvem o que sobrar.

Se a sua gravação ficar abaixo da meta, a ordem de tentativa é: afastar o celular da caixa de som e baixar a música, usar uma API no mesmo trecho e comparar, e só então trocar o modelo.

## O que foi medido

### Gravações

| Gravação | Duração | Conteúdo |
| --- | --- | --- |
| Conversas reais (4) | 5 min cada | Entrevistas de 3 e 4 pessoas gravadas em São Paulo, do [NURC-SP](https://huggingface.co/datasets/nilc-nlp/NURC-SP_Corpus_Minimo) (licença MIT) |
| Mesa simulada | 8 min | Seis vozes reais (NURC-SP e [CORAA-MuPe](https://huggingface.co/datasets/nilc-nlp/CORAA-MUPE-ASR)) em frases soltas, com eco de sala e falas que se atropelam |
| Mesa com música | 8 min | A mesma mesa, com violão sintetizado 10 dB abaixo da fala e dados rolando |
| Só ruído | 2 min | Violão e dados, sem voz |
| Nomes | 1,7 min | Frases de RPG com 20 nomes inventados, ditas por três vozes sintéticas |
| Conversa longa | 30 min | NURC-SP, para conferir a numeração das vozes |

As conversas reais são mais limpas que uma mesa de RPG. A mesa simulada é mais difícil em um ponto: as frases não têm relação entre si, e o contexto não ajuda o modelo nem quem lê.

### Sentido mantido

Os fatos de cada conversa foram listados a partir da transcrição humana, antes de ler a saída do app. Cada um recebeu inteiro, pela metade ou perdido. Quem avaliou foi uma pessoa só, o próprio assistente que escreveu o app, e a saída do modo Rápido foi lida depois da saída do Preciso.

| Gravação | Preciso: inteiro, metade, perdido | Rápido: inteiro, metade, perdido |
| --- | --- | --- |
| real-255a, 42 fatos | 38, 2, 2 | 38, 4, 0 |
| real-255b, 37 fatos | 36, 1, 0 | 36, 1, 0 |
| real-333a, 41 fatos | 32, 9, 0 | 30, 7, 4 |
| real-333b, 40 fatos | 33, 5, 2 | 30, 7, 3 |
| **Total, 160 fatos** | **139, 17, 4** | **134, 19, 7** |

Com 160 fatos, o intervalo de 95% do Preciso vai de 81% a 91% inteiros, e o do Rápido, de 77% a 89%.

Nas mesas simuladas a conta é por fala (112), só no Preciso:

| Gravação | Inteira | Pela metade | Perdida |
| --- | --- | --- | --- |
| Mesa simulada | 61 (54%) | 34 (30%) | 17 (15%) |
| Mesa com música | 26 (23%) | 44 (39%) | 42 (38%) |

Exemplos de troca de sentido: "sem dinheiro" virou "esse dinheiro", "programas" virou "problemas", "a miss" virou "Alice". A tela marca trecho duvidoso como [inaudível], mas estes passaram porque o modelo estava seguro deles.

### Palavras erradas

Serve de alarme interno para comparar versões. Entre parênteses: faltando, trocadas e sobrando.

| Gravação | Preciso | Rápido |
| --- | --- | --- |
| real-255a, 811 palavras | 10,5% (58, 22, 5) | 17,8% (83, 54, 7) |
| real-255b, 769 | 5,6% (29, 11, 3) | 7,3% (26, 25, 5) |
| real-333a, 772 | 20,6% (99, 45, 15) | 25,8% (132, 56, 11) |
| real-333b, 888 | 25,9% (158, 58, 14) | 26,6% (169, 62, 5) |
| **Conversas reais, 3.240** | **16,0%** | **19,6%** |
| Mesa simulada, 1.481 | 25,9% (219, 146, 18) | 32,4% (293, 173, 14) |
| Mesa com música, 1.481 | 47,9% (487, 210, 13) | 41,7% (312, 289, 17) |
| Só ruído | nenhuma palavra inventada | nenhuma palavra inventada |

O Rápido tinha 27,9% nas conversas reais. O modelo passava para o inglês no meio de janelas longas ("The only Vittorious that I conceived"). O app agora percebe a troca e ouve o trecho de novo em pedaços curtos.

### Nomes do glossário

O modo Preciso recebe os nomes antes de ouvir, e os dois modos corrigem depois o que soa igual a um nome da lista.

| Modo | Só o modelo | Com a correção pelo som |
| --- | --- | --- |
| Preciso | 46 de 58 | 48 de 58 |
| Rápido | 15 de 58 | 38 de 58 |

Nenhum nome do glossário apareceu onde não foi dito, nas nove medições feitas com o glossário ligado. Vozes sintéticas falam mais claro que uma mesa, então o número real deve ser menor.

### Vozes

Erro é a parte do tempo de fala sem pessoa ou com a pessoa errada.

| Gravação | Erro | Pessoas encontradas |
| --- | --- | --- |
| real-255a | 8,2% | 4 de 4 |
| real-255b | 8,6% | 4 de 4 |
| real-333a | 18,8% | 2 de 3 |
| real-333b | 27,9% | 2 de 3 |
| Mesa simulada | 24,4% | 6 de 6 |
| Mesa com música | 39,2% | 12, onde havia 6 |
| Conversa longa, 30 min | 9,2% | 5, onde havia 4; mesma numeração do início ao fim |

### Tempo e memória

Medidos pelo caminho completo do app, sem outra carga, em uma máquina de 4 núcleos (Xeon de 2,3 GHz).

| Etapa | Velocidade | Sessão de 4 horas |
| --- | --- | --- |
| Transcrição, Preciso | 3,1 vezes o tempo do áudio | 1 h 17 min |
| Transcrição, Rápido | 13,9 a 18,7 vezes | 13 a 17 min |
| Separação das vozes | 10,1 vezes | 24 min |

O processo inteiro chega a 2,3 GB de memória no Preciso e a 1,5 GB no Rápido. O Preciso pedia de 3,0 a 3,2 GB antes de o app desligar a reserva de memória do ONNX Runtime; o texto que sai é o mesmo. Pela conta, um celular com 4 GB de memória precisa do Rápido, e só o teste no celular confirma a partir de quanto o Preciso cabe.

## Aparelho e API lado a lado

| | Preciso | Rápido | API |
| --- | --- | --- | --- |
| Acerto | 87% dos fatos inteiros | 84% | sem medida, falta chave |
| Tempo | 3,1 vezes o tempo do áudio na máquina de teste; no celular, sem medida | 13,9 a 18,7 vezes na máquina de teste; no celular, sem medida | sem medida; depende da internet |
| Bateria | sem medida, falta celular | sem medida; usa o processador por 4 a 6 vezes menos tempo | sem medida |
| Memória no pico | 2,3 GB | 1,5 GB | só a separação de vozes |
| Download único | 1,1 GB | 0,7 GB | 36 MB, para separar as vozes |
| Custo de 4 h | nenhum | nenhum | US$ 0,16 (Groq) ou US$ 1,08 (OpenAI) |
| Áudio sai do aparelho | não | não | sim |
| Usa os nomes do glossário ao ouvir | sim | não | sim |

Preços de dezembro de 2026: [OpenAI gpt-transcribe](https://developers.openai.com/api/docs/models/gpt-transcribe), US$ 0,0045 por minuto; [Groq whisper-large-v3-turbo](https://console.groq.com/docs/models), US$ 0,04 por hora. O [plano gratuito da Groq](https://console.groq.com/docs/rate-limits?tab=free) aceita 100 pedidos por dia; com os pedaços de até 28 s que o app envia, são cerca de 47 minutos de áudio por dia.

O resumo narrativo e a revisão mandam só texto. Pela conta que o app mostra antes de enviar, uma sessão de 4 horas custa:

| Provedor e modelo sugerido | Resumo narrativo | Revisão |
| --- | --- | --- |
| OpenAI, gpt-6.2-sol | US$ 0,51 | US$ 0,78 |
| Anthropic, claude-opus-5-6 | US$ 1,03 | US$ 1,55 |
| Google, gemini-3.8-flash | US$ 0,38 | US$ 0,58 |
| Groq, gpt-oss-120b | US$ 0,05 | US$ 0,07 |

A conta usa 62.800 letras por hora, média das cinco gravações de conversa, e 3,5 letras por token. Nenhuma cobrança real foi conferida.

## O que falta medir, e como

1. **Sua mesa.** Importe no app 10 minutos de uma sessão real e confira os fatos pela tabela da meta. É a medida que mais pode mudar a conclusão.
2. **Celular.** Com o app instalado e o celular fora da tomada, transcreva um áudio de 30 minutos em cada modo e anote o tempo e a bateria antes e depois.
3. **API.** Cadastre uma chave em Ajustes, escolha "Por API" e transcreva o mesmo trecho do item 1.

## Escolhas que saíram do teste

- O som vai para o modelo em janelas de 18 a 29 s, cortadas no ponto mais silencioso. Frase a frase, os dois modelos erraram mais.
- Palavra com certeza abaixo de 0,2 vira [inaudível]. Em 2.634 palavras que não entraram na escolha do corte, 108 foram escondidas: 85% delas estavam erradas, e 0,7% das certas se perderam.
- Frase com certeza média abaixo de 0,4 vira [inaudível] inteira.
- Os nomes do glossário entram em uma lista só. Um nome por frase fazia o modelo copiar a lista no lugar da conversa: 22 nomes inventados em 2 minutos.
- Para comparar versões do app ou trocar um modelo, rode antes e depois: `./gradlew :compartilhado:medir --args="<modelos> <saída> <turbo|parakeet|vozes> <áudio.wav>"`.

Modelos comparados e deixados de fora: NVIDIA pt (licença sem uso comercial), Cohere Transcribe nano (30% e 67% de palavras erradas em trechos de 3 minutos), Whisper small (31%) e Qwen3-ASR (34%).
