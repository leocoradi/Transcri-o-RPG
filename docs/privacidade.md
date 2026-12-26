# Privacidade

Áudio, amostras de voz e textos ficam no aparelho. Eles só saem se você ligar um provedor e mandar enviar, e vão só para ele. O Rolou não tem conta nem servidor próprio, e não coleta dados de uso.

```mermaid
flowchart LR
    hf["Hugging Face"] -- "modelos de fala,<br>uma vez" --> aparelho
    subgraph aparelho["Seu celular ou computador"]
        audio["Áudio"] --> texto["Transcrição<br>e vozes"] --> basico["Resumo básico"]
    end
    texto -. "resumo narrativo<br>ou revisão" .-> llm["Provedor<br>que você escolher"]
    audio -. "modo Por API" .-> api["OpenAI ou Groq"]
    classDef fica fill:#223F86,stroke:#9DB7F5,color:#fff
    classDef sai fill:#FFBE3D,stroke:#B36A00,color:#10182B
    class audio,texto,basico fica
    class llm,api sai
    style aparelho fill:transparent,stroke:#7C8AA5
    style hf fill:transparent,stroke:#7C8AA5
```

As linhas tracejadas só existem depois que você liga a função e toca no botão de envio.

## O que sai, quando e para onde

| Quando | O que sai | Para onde |
| :--- | :--- | :--- |
| *Baixar modelo* ou primeira transcrição | O pedido dos arquivos dos modelos | huggingface.co |
| *Enviar e resumir* ou *Enviar e revisar* | O texto da transcrição e os nomes do glossário | O provedor escolhido |
| *Enviar e transcrever*, no modo *Por API* | O áudio e os nomes do glossário | OpenAI ou Groq |
| *Salvar chave* | A chave, para testar | O provedor dela |
| *Resumir* ou *Revisar*, com *Neste computador* | Nada sai: o texto vai para o Ollama, na mesma máquina | 127.0.0.1 |

No resumo e na revisão, as pessoas vão como Pessoa 1, Pessoa 2. Os nomes que você deu a elas, o nome da sessão e o da campanha ficam no aparelho. O que foi dito em voz alta na mesa vai no texto, inclusive nomes de verdade.

Tudo o que sai usa HTTPS. O ONNX Runtime, biblioteca que roda os modelos de fala, vem de fábrica com envio de dados de uso à Microsoft; o Rolou desliga esse envio antes de ela carregar.

## O que cada provedor faz com o que recebe

Regras publicadas por eles para a API, consultadas em dezembro de 2026. Elas mudam: confira a página antes de enviar.

| Provedor | O que ele diz |
| :--- | :--- |
| [OpenAI](https://developers.openai.com/api/docs/guides/your-data) | Guarda por até 30 dias para investigar abuso. Só treina modelos com isso se você autorizar |
| [Anthropic](https://privacy.claude.com/en/articles/7996866-how-long-do-you-store-my-organization-s-data) | Apaga em até 30 dias, salvo exceções como texto que viole as regras de uso. Por padrão, não treina modelos com isso |
| [Groq](https://console.groq.com/docs/your-data) | Por padrão, não guarda. Pode registrar por até 30 dias para investigar falha ou abuso |
| [Google, com cobrança ligada](https://ai.google.dev/gemini-api/terms) | Guarda por tempo limitado para investigar abuso e não usa para melhorar os produtos |
| [Google, plano grátis](https://ai.google.dev/gemini-api/terms) | Usa para melhorar os produtos, e revisores humanos podem ler. Pede para não mandar dados pessoais |
| [NVIDIA, acesso de teste](https://assets.ngc.nvidia.com/products/api-catalog/legal/NVIDIA%20API%20Trial%20Terms%20of%20Service.pdf) | Guarda por 30 dias, pode usar para melhorar os modelos e pede para não mandar dados pessoais |

## Chaves de API

As chaves ficam cifradas com AES-256-GCM. A chave que abre essa cifra fica no cofre do sistema: Android Keystore, Gerenciador de Credenciais do Windows, Chaves do macOS, GNOME Keyring ou KWallet no Linux.

Depois de salva, uma chave só aparece pelos quatro últimos caracteres e só é enviada ao provedor dela. Apagar a chave em *Ajustes* tira do aparelho. Para ela parar de valer, apague também no site do provedor.

## O que fica guardado no aparelho

| O que | Quando some |
| :--- | :--- |
| Áudio, amostras de voz, transcrição e resumos | Ao tocar em *Apagar sessão* |
| Assinaturas de voz, usadas para separar as pessoas | Sozinhas, quando a transcrição fica pronta |
| Campanhas e glossários | Ao apagar a campanha |
| Chaves de API | Ao apagar a chave em *Ajustes* |

No Android, tudo isso fica na área privada do app. Ela não entra na cópia de segurança na nuvem nem na troca de aparelho, e some quando o app é desinstalado. No computador, fica em uma [pasta do seu usuário](instalar.md#onde-ficam-as-sessões).

## Permissões no Android

| Permissão | Para quê |
| :--- | :--- |
| Microfone | Gravar. O Android pergunta na primeira vez |
| Notificações | Mostrar que a gravação continua com a tela apagada e avisar de bateria, espaço e microfone |
| Internet e estado da rede | Baixar os modelos e falar com o provedor, se você ligar um |
| Serviço em primeiro plano e processador acordado | Gravar, transcrever e enviar com a tela apagada |

## O que o app não protege

- **Arquivos no computador.** As sessões não são cifradas: quem usa a sua conta do sistema consegue abrir. A cifra de disco do próprio sistema cobre perda e roubo da máquina.
- **O que saiu do app.** Texto copiado, arquivo exportado e o que foi enviado a um provedor continuam existindo depois que você apaga a sessão.
- **O combinado com a mesa.** O app só grava depois de *Todo mundo concordou*, e isso é um lembrete: ele não registra quem concordou.
