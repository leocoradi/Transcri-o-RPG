# Licenças de terceiros

O que vai dentro do app ou é baixado por ele, com a licença declarada por cada projeto. Os textos estão em [`licencas/`](licencas) e acompanham o app do computador.

## Modelos de fala (baixados na primeira transcrição)

| Modelo | Uso | Licença |
| --- | --- | --- |
| [Whisper large-v3-turbo](https://huggingface.co/openai/whisper-large-v3-turbo), da OpenAI | Modo Preciso | MIT |
| [Parakeet TDT 0.6B v3](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3), da NVIDIA | Modo Rápido | CC BY 4.0, com o crédito em Ajustes |
| [pyannote segmentation 3.0](https://huggingface.co/pyannote/segmentation-3.0) | Separação das vozes | MIT |
| [3D-Speaker CAM++](https://github.com/modelscope/3D-Speaker) | Assinatura de voz | Apache 2.0 |
| [Silero VAD](https://github.com/snakers4/silero-vad) | Detector de voz | MIT |

As versões em 8 bits vêm dos repositórios do [sherpa-onnx no Hugging Face](https://huggingface.co/csukuangfj), com revisão fixa e hash conferido.

## Bibliotecas

| Biblioteca | Onde | Licença |
| --- | --- | --- |
| Kotlin, kotlinx.coroutines, kotlinx.serialization | Android e computador | Apache 2.0 |
| Compose Multiplatform, Skiko, AndroidX, JSpecify | Android e computador | Apache 2.0 |
| [Skia](https://skia.org), dentro do Skiko | Computador | BSD de 3 cláusulas |
| [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) | Android e computador | Apache 2.0 |
| [ONNX Runtime](https://github.com/microsoft/onnxruntime) | Android e computador | MIT |
| [FFmpeg](https://ffmpeg.org/legal.html), pelo pacote da Bytedeco sem as partes GPL | Computador, para abrir áudio importado | LGPL 3 ou posterior |
| JavaCPP | Computador | Apache 2.0 |
| java-keyring | Computador, para o cofre de senhas do sistema | BSD de 3 cláusulas |
| jkeychain | macOS | BSD de 2 cláusulas |
| secret-service, dbus-java, SLF4J | Linux | MIT |
| hkdf | Linux | Apache 2.0 |
| JNA | Computador | Apache 2.0 ou LGPL 2.1 |
| OpenJDK 21 | Computador, dentro do instalador | GPL 2 com exceção Classpath |

O FFmpeg fica em bibliotecas separadas dentro da pasta do app e pode ser trocado por outra compilação da mesma versão, como a LGPL pede. A licença foi lida da própria biblioteca (`avcodec_license`). O código-fonte do FFmpeg 8.1.2 está em [ffmpeg.org/releases](https://ffmpeg.org/releases/), e a receita da compilação, nos [JavaCPP Presets](https://github.com/bytedeco/javacpp-presets). O do OpenJDK está em [openjdk.org](https://openjdk.org/projects/jdk-updates/).

## Imagens e fontes

| Item | Licença |
| --- | --- |
| Fonte [Archivo](https://github.com/Omnibus-Type/Archivo), na tela e no PDF | SIL Open Font License 1.1, texto em `marca/fontes/OFL.txt` |
| Ícones [Material Symbols](https://github.com/google/material-design-icons) | Apache 2.0 |
| Símbolo e nome Rolou | Feitos para este projeto. Falta a busca de marca no INPI e a busca reversa da imagem |
