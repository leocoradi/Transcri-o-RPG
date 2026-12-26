# Montar e mudar o app

O Rolou é escrito em Kotlin com Compose Multiplatform. O celular e o computador usam o mesmo código de gravação, fala, resumo, LLM, exportação e telas.

## Montar o app do celular

Precisa do JDK 21 e do Android SDK 37.2.

```sh
./gradlew :android:assembleRelease
```

O arquivo sai sem assinatura. Crie a sua chave uma vez e guarde fora do projeto:

```sh
keytool -genkeypair -keystore ~/rolou.jks -alias rolou -keyalg RSA -keysize 4096 -validity 10000
```

Assine e instale:

```sh
$ANDROID_HOME/build-tools/37.0.0/apksigner sign --ks ~/rolou.jks --out rolou.apk android/build/outputs/apk/release/android-release-unsigned.apk
adb install -r rolou.apk
```

> [!WARNING]
> O Android só atualiza o app quando a assinatura é a mesma. Com outra chave é preciso desinstalar antes, e isso apaga todas as sessões.

## Montar o app do computador

Precisa do JDK 21. É o caminho para o macOS e para as distribuições de Linux que não têm arquivo pronto.

```sh
./gradlew :computador:run
./gradlew :computador:packageDistributionForCurrentOS
```

O primeiro comando abre o app. O segundo monta o instalador do sistema em que você está (`.msi`, `.dmg` ou `.deb`) em `computador/build/compose/binaries/main`. Até agora só o `.deb` foi montado e instalado.

`./gradlew :computador:createDistributable` monta só a pasta do app, que abre sem instalar. No Windows, essa pasta compactada é o `windows.zip`. O da 0.2.1 foi montado no Linux, com o `jpackage` do Windows em um simulador; o comando ainda não rodou em um Windows de verdade.

## Testar

```sh
./gradlew :compartilhado:computadorTest
./gradlew :compartilhado:lintAndroidMain
```

O primeiro comando cobre a gravação em blocos e a recuperação depois de uma queda, as etapas da transcrição e das vozes, a exportação, as chaves, o envio à LLM com um servidor local e as telas. Ele não roda os modelos de fala: o acerto deles é medido à parte, com um áudio seu, como mostra o fim do [teste técnico](fase-3-teste-tecnico.md#escolhas-que-saíram-do-teste). O segundo procura chamadas que só existem em Android mais novo que o 8: elas passam nos testes do computador e fecham o app em celular antigo.

## Pastas

| Pasta | O que tem |
| :--- | :--- |
| `compartilhado` | O que é igual no celular e no computador |
| `android` | Aplicativo do celular |
| `computador` | Aplicativo do computador |
| `assetmanager` | Classe vazia do Android que a biblioteca de fala exige para abrir no computador |
| `marca` | Manual de marca, símbolo, ícones e protótipo |
| `docs` | Estes guias, as telas e o teste técnico |

Dentro de `compartilhado/src`, `jvmComumMain` tem quase tudo, e `commonMain` tem cores, medidas e tipografia. `androidMain` e `computadorMain` têm o que muda em cada sistema: microfone, som, seletor de arquivo, cofre de chaves e notificação.

| Pacote | Cuida de |
| :--- | :--- |
| `audio` | Gravação em blocos, avisos, player e conversão para 16 kHz |
| `fala` | Modelos, transcrição, vozes e glossário |
| `resumo` | Resumo básico e narrativo |
| `llm` | Provedores, chaves, divisão em partes e revisão |
| `exporta` | Markdown, TXT e PDF |
| `dados` | O que vai para o disco |
| `rede` | Downloads, envios, espera e repetição |
| `ui` | Telas |

## Do áudio ao resumo

```mermaid
flowchart TD
    entrada["Microfone ou arquivo"] --> blocos["Blocos de 60 s<br>16 kHz, mono"]
    blocos --> texto["Texto com a hora<br>Whisper, Parakeet ou API"]
    blocos --> vozes["Quem falou e quando<br>pyannote e 3D-Speaker"]
    texto --> monta["Montagem das falas<br>e nomes pelo glossário"]
    vozes --> monta
    monta --> basico["Resumo básico"]
    monta -. "se ligado" .-> llm["LLM, em partes"]
    classDef fica fill:#223F86,stroke:#9DB7F5,color:#fff
    classDef sai fill:#FFBE3D,stroke:#B36A00,color:#10182B
    class entrada,blocos,texto,vozes,monta,basico fica
    class llm sai
```

Cada etapa anota no disco o que terminou. Se o app parar, ele continua do trecho seguinte.

## Como uma sessão fica no disco

```text
ajustes.json              modo de transcrição, funções ligadas e provedores
chaves.json               chaves de API cifradas
modelos/                  modelos de fala baixados
dados/
  campanhas.json          campanhas e glossários
  sessoes/<id>/
    sessao.json           nome, data, campanha, momentos marcados e etapa
    som/00001.wav         um arquivo por minuto
    transcricao.json      falas, pessoas e correções
    resumo.jsonl          partes que a LLM já respondeu
    revisao.jsonl         sugestões da revisão, até você aceitar ou recusar
    texto.jsonl           só durante a transcrição
    vozes.jsonl           só durante a transcrição
```

## Onde mexer

| Para mudar | Arquivo em `compartilhado/src/jvmComumMain/kotlin/rolou` |
| :--- | :--- |
| O modelo sugerido ou o preço de um provedor | `llm/Provedor.kt` |
| Os assuntos do resumo narrativo | `resumo/Narrativo.kt` |
| Os modelos de fala, com endereço, versão e hash | `fala/Modelos.kt` |
| O corte de certeza do [inaudível] | `fala/Duvida.kt` |

Comentários com `shortcut:` marcam um limite conhecido e quando vale mudar.

## Refazer as telas da documentação

As imagens de `docs/imagens` saem de um teste, que monta as telas do app com uma sessão de exemplo:

```sh
./gradlew :compartilhado:computadorTest --tests "*DocumentacaoTest*"
cp compartilhado/build/telas/doc/*.webp docs/imagens/
```

## Lançar uma versão

1. Aumente `versionCode` e `versionName` em `android/build.gradle.kts` e `packageVersion` em `computador/build.gradle.kts`.
2. Rode os testes, monte os pacotes e assine o APK com a mesma chave de antes.
3. Anexe os arquivos a uma [versão nova](https://github.com/leocoradi/Transcri-o-RPG/releases/new) no GitHub. Eles não cabem no repositório, que recusa arquivo com mais de 100 MB.

A chave de assinatura e a senha dela nunca entram no repositório.
