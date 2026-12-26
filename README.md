# Rolou

Grava, transcreve e resume sessões de RPG de mesa em português, no Android e no computador (Windows, macOS e Linux). A transcrição e a separação de vozes rodam no aparelho. Texto ou áudio só sai dele se você ligar um provedor em Ajustes. O app também não manda dados de uso: o envio que o ONNX Runtime traz ligado de fábrica é desligado antes de a biblioteca carregar.

## Instalar no celular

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

O Android só atualiza o app quando a assinatura é a mesma. Com outra chave é preciso desinstalar antes, e isso apaga todas as sessões. A cópia automática do Android também fica desligada, para o áudio não sair do aparelho: trocar de celular não leva as sessões.

Na primeira transcrição o app baixa os modelos de fala: 1,1 GB no modo Preciso ou 0,7 GB no Rápido.

## Instalar no computador

Precisa do JDK 21.

```sh
./gradlew :computador:run
./gradlew :computador:packageDistributionForCurrentOS
```

O primeiro comando abre o app. O segundo monta o instalador do sistema em que você está (.msi, .dmg ou .deb) em `computador/build/compose/binaries/main`.

As sessões ficam em `%LOCALAPPDATA%\Rolou` no Windows, em `~/Library/Application Support/Rolou` no macOS e em `~/.local/share/rolou` no Linux. Desinstalar o app não apaga essa pasta.

## Testar

```sh
./gradlew :compartilhado:computadorTest
```

Cobre gravação em blocos e recuperação, junção da transcrição, vozes, exportação, chaves, envio à LLM com um servidor local e as telas. Para medir o acerto da transcrição em um áudio seu, veja o fim de `docs/fase-3-teste-tecnico.md`.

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
