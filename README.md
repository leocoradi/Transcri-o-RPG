# Rolou

Grava, transcreve e resume sessões de RPG de mesa em português, no Android e no computador (Windows, macOS e Linux). A transcrição e a separação de vozes rodam no aparelho. O áudio pode ser gravado no app ou vir de um arquivo, pelo botão *Importar áudio*, no alto da lista de sessões. Texto ou áudio só sai dele se você ligar um provedor em Ajustes. O app também não manda dados de uso: o envio que o ONNX Runtime traz ligado de fábrica é desligado antes de a biblioteca carregar.

## Instalar no celular

Precisa de Android 8 ou mais novo. O app não está em loja nenhuma.

1. No celular, abra as [versões publicadas](https://github.com/leocoradi/Transcri-o-RPG/releases) e baixe o arquivo `.apk` da mais recente.
2. Abra o arquivo. Na primeira vez, o Android pede para liberar a instalação pelo navegador: toque em *Configurações*, ligue *Permitir desta fonte* e volte.
3. Toque em *Instalar*. Em Samsung, desligue antes o *Bloqueador automático*, em *Configurações > Segurança e privacidade*, e ligue de novo depois.

Na primeira transcrição o app baixa os modelos de fala: 1,1 GB no modo Preciso ou 0,7 GB no Rápido.

Versão nova instala por cima e mantém as sessões. Desinstalar o app apaga todas elas. A cópia automática do Android fica desligada, para o áudio não sair do aparelho: trocar de celular não leva as sessões.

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

O Android só atualiza o app quando a assinatura é a mesma. Com outra chave é preciso desinstalar antes, e isso apaga todas as sessões. Aumente o `versionCode` em `android/build.gradle.kts` a cada versão.

## Instalar no computador

No Windows 10 ou 11 de 64 bits:

1. Abra as [versões publicadas](https://github.com/leocoradi/Transcri-o-RPG/releases) e baixe o arquivo terminado em `windows.zip`.
2. Clique nele com o botão direito, escolha *Extrair Tudo* e abra o `Rolou.exe` de dentro da pasta `Rolou`.
3. O programa não tem assinatura digital, e o Windows avisa na primeira vez: clique em *Mais informações* e em *Executar assim mesmo*.

Para trocar de versão, feche o app, apague a pasta e extraia a nova. As sessões ficam em outro lugar e continuam lá.

No Ubuntu 24.04 ou mais novo, baixe o `.deb` e rode `sudo apt install ./` seguido do nome do arquivo.

No notebook, grave com a tampa aberta e, se der, ligado na tomada. Com a tampa fechada ele dorme, e a gravação é interrompida. No Windows, a tela fica acesa enquanto grava.

As sessões ficam em `%LOCALAPPDATA%\Rolou` no Windows, em `~/Library/Application Support/Rolou` no macOS e em `~/.local/share/rolou` no Linux. Desinstalar o app não apaga essa pasta.

## Montar o app do computador

É o caminho para o macOS e para as outras distribuições de Linux, que não têm arquivo pronto. Precisa do JDK 21.

```sh
./gradlew :computador:run
./gradlew :computador:packageDistributionForCurrentOS
```

O primeiro comando abre o app. O segundo monta o instalador do sistema em que você está (.msi, .dmg ou .deb) em `computador/build/compose/binaries/main`. Aumente o `packageVersion` em `computador/build.gradle.kts` a cada versão. `:computador:createDistributable` monta só a pasta do app, que funciona sem instalar: é ela que vai no `windows.zip`.

## Usar uma LLM

Resumo narrativo e revisão da transcrição são opcionais. Eles usam uma chave de API sua, cadastrada em Ajustes, da OpenAI, da Anthropic, do Google, da Groq ou da NVIDIA. No app do computador também dá para usar um modelo que roda nele, sem chave.

Três deles têm acesso grátis:

- **Groq** ([chave](https://console.groq.com/keys)): com o limite de 200 mil tokens por dia, uma sessão de 2 horas cabe em um dia e uma de 4 horas leva dois. O app para na cota e continua de onde parou. Esse tempo vem de uma simulação com os limites publicados.
- **Google** ([chave](https://aistudio.google.com/apikey)): no plano grátis, ele usa o texto para melhorar os produtos dele, e gente da equipe pode ler.
- **NVIDIA** ([chave](https://build.nvidia.com)), com os modelos Nemotron: o acesso é para teste. Pelos [termos](https://assets.ngc.nvidia.com/products/api-catalog/legal/NVIDIA%20API%20Trial%20Terms%20of%20Service.pdf), ela guarda o texto por 30 dias, pode usar para melhorar os modelos dela e pede que não haja dados pessoais.

### Qwen4 no computador

1. Instale o [Ollama](https://ollama.com/download).
2. No terminal, baixe o modelo, de 37 GB: `ollama pull qwen4`
3. No Rolou, abra uma sessão transcrita e toque em *Resumo* e em *Ligar o resumo narrativo*. Escolha *Neste computador*, toque em *Usar* e em *Resumir*.

O `qwen4` pede cerca de 24 GB de memória livre. Com 16 GB, baixe o `qwen3.5`, de 6,6 GB, e escreva esse nome no campo *Modelo*. O texto não sai do computador: o app recusa os modelos do Ollama que rodam nos servidores dele, os de nome terminado em `cloud`. O Ollama consulta ollama.com sozinho para ver que modelos existem, sem mandar o seu texto. Com a variável de ambiente `OLLAMA_NO_CLOUD=1` ele desliga essa consulta e os modelos de fora.

Este caminho foi testado no Linux com o Qwen3.5 de 4 bilhões de parâmetros. O `qwen4` ainda não rodou com o app, porque a máquina de teste tem 16 GB. Sem placa de vídeo, o modelo de teste escreveu cerca de 5 tokens por segundo.

## Testar

```sh
./gradlew :compartilhado:computadorTest
./gradlew :compartilhado:lintAndroidMain
```

O primeiro comando cobre gravação em blocos e recuperação, junção da transcrição, vozes, exportação, chaves, envio à LLM com um servidor local e as telas. O segundo procura chamadas que só existem em Android mais novo que o 8: elas passam nos testes do computador e fecham o app em celular antigo. Para medir o acerto da transcrição em um áudio seu, veja o fim de `docs/fase-3-teste-tecnico.md`.

## Pastas

| Pasta | O que tem |
| --- | --- |
| `compartilhado` | Tudo que é igual no celular e no computador: gravação, fala, resumo, LLM, exportação e telas |
| `android` | Aplicativo do celular |
| `computador` | Aplicativo do computador |
| `assetmanager` | Classe vazia do Android que a biblioteca de fala exige para abrir no computador |
| `marca` | Manual de marca, símbolo, ícones e protótipo |
| `docs` | Teste técnico da transcrição |

Licenças de terceiros em `LICENCAS.md`.
