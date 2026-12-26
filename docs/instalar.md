# Instalar o Rolou

O app não está em loja nenhuma. Os arquivos ficam nas [versões publicadas](https://github.com/leocoradi/Transcri-o-RPG/releases) deste repositório.

## No celular Android

Precisa de Android 8 ou mais novo.

1. No celular, abra as [versões publicadas](https://github.com/leocoradi/Transcri-o-RPG/releases) e baixe o arquivo `.apk` da mais recente.
2. Abra o arquivo. Na primeira vez, o Android pede para liberar a instalação pelo navegador: toque em *Configurações*, ligue *Permitir desta fonte* e volte.
3. Toque em *Instalar*. Se o Play Protect avisar que não conhece o app, deixe verificar e siga.

> [!TIP]
> Em Samsung, o [Bloqueador automático](https://www.samsung.com/br/support/mobile-devices/proteja-seu-dispositivo-galaxy-com-a-nova-funcao-auto-blocker/) costuma impedir a instalação. Desligue em *Configurações > Segurança e privacidade* e ligue de novo depois.

> [!NOTE]
> O Google anunciou que [em 2027](https://developer.android.com/developer-verification/guides) os celulares certificados só vão instalar, do jeito comum, apps de desenvolvedor registrado. O Rolou não tem esse registro. Quando a regra chegar às instalações diretas, instalar ou atualizar o app vai pedir o [fluxo avançado](https://developer.android.com/developer-verification/guides/faq), um ajuste feito uma vez no celular, com um dia de espera.

## No Windows

Precisa de Windows 10 ou 11 de 64 bits.

1. Abra as [versões publicadas](https://github.com/leocoradi/Transcri-o-RPG/releases) e baixe o arquivo terminado em `windows.zip`.
2. Clique nele com o botão direito, escolha *Extrair Tudo* e abra o `Rolou.exe` de dentro da pasta `Rolou`.
3. O programa não tem assinatura digital, e o Windows avisa na primeira vez: clique em *Mais informações* e em *Executar assim mesmo*.

## No Ubuntu

Precisa do Ubuntu 24.04 ou mais novo, de 64 bits. Baixe o arquivo terminado em `linux.deb` e, na pasta dele, rode:

```sh
sudo apt install ./Rolou-*-linux.deb
```

## No macOS e em outras distribuições de Linux

Não há arquivo pronto. O instalador é montado a partir do código: veja [Montar o app do computador](desenvolver.md#montar-o-app-do-computador).

## Modelos de fala

Na primeira transcrição, o app baixa os modelos que vai usar. A escolha fica em *Ajustes*, e *Baixar modelo*, na mesma tela, adianta o download enquanto você está no Wi-Fi.

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="imagens/ajustes-escuro.webp">
    <img alt="Tela Ajustes com os modos No aparelho, preciso, No aparelho, rápido e Por API, o botão Baixar modelo com 1,1 GB e as funções de LLM desligadas." src="imagens/ajustes.webp" width="230">
  </picture>
</p>

| Modo | Download | Memória livre | Para quem serve |
| :--- | :--- | :--- | :--- |
| *No aparelho, preciso* (padrão) | 1,1 GB | 2,5 GB | Mesa com muitos nomes inventados |
| *No aparelho, rápido* | 0,7 GB | 1,9 GB | Celular com pouca memória ou pouca bateria |
| *Por API* | 36 MB | não medida | Quem tem chave da OpenAI ou da Groq. O áudio sai do aparelho |

Depois do download, gravar, transcrever, separar as vozes e gerar o resumo básico funcionam sem internet. O áudio ocupa 115 MB por hora: uma sessão de 4 horas dá 460 MB.

## Atualizar

- **Android:** instale a versão nova por cima. As sessões continuam lá.
- **Windows:** feche o app, apague a pasta `Rolou` e extraia a nova.
- **Ubuntu:** instale o arquivo novo do mesmo jeito que o primeiro.

## Onde ficam as sessões

| Sistema | Pasta | Ao desinstalar |
| :--- | :--- | :--- |
| Android | Área privada do app | Todas as sessões são apagadas |
| Windows | `%LOCALAPPDATA%\Rolou` | A pasta continua |
| macOS | `~/Library/Application Support/Rolou` | A pasta continua |
| Linux | `~/.local/share/rolou` | A pasta continua |

> [!WARNING]
> No Android, desinstalar o app apaga tudo, e trocar de celular não leva as sessões: a cópia automática fica desligada para o áudio não sair do aparelho. Exporte antes os textos que quiser guardar. O app não exporta o áudio.
