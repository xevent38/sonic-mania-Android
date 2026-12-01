# Especificação do menu ClassicMania

## Objetivo

Preparar a integração de um menu retrô de plataforma 2D dos anos 90 ao port Android de Sonic Mania, preservando o jogo executado pelo motor real RSDKv5.

## Menu inicial

- **Jogar**: entrar na execução do jogo.
- **Opções**: abrir as configurações.
- **Créditos**: mostrar os créditos.
- Orientação de navegação: setas para escolher, Enter para confirmar, Esc para voltar; mouse e toque também devem funcionar.

## Opções

A tela de opções deve ter três abas:

### Gráficos

- Contador de FPS, com opção de ligar/desligar.
- Limite de FPS que controle a cadência real do motor.
- Filtro CRT aplicado à imagem renderizada.
- Tamanho do pixel.
- Suavização.
- Tela cheia.

### Controles

- Remapeamento das teclas de jogo.
- Navegação e confirmação por teclado, mouse, toque e controle.

### Áudio

- Volume da música.
- Volume dos efeitos sonoros.

## Pausa durante o jogo

O menu de pausa deve reutilizar o visual do menu principal e oferecer:

- Continuar.
- Opções.
- Voltar ao menu inicial.

A pausa precisa suspender a simulação do jogo de verdade, não apenas desenhar uma tela sobre o jogo.

## Controles e gamepad

- Gamepad: D-pad ou analógico para navegar e jogar.
- Celular: botões virtuais na tela.
- Teclado, mouse e toque também devem funcionar.
- As teclas remapeadas devem chegar ao jogador no motor do jogo.

## Identidade visual

- Fundo xadrez animado.
- Faixas diagonais.
- Botões inclinados.
- Arte e código originais, sem copiar assets protegidos de terceiros.

## Persistência

As configurações devem permanecer salvas entre execuções. A proposta original menciona `localStorage`; no app Android nativo, a persistência deverá usar armazenamento compatível com o aplicativo (por exemplo, preferências Android), a menos que a interface seja executada em um WebView.

## Integração técnica — estado verificado em 2026-12-01

O repositório `xevent38/sonic-mania-Android` é uma configuração de build para Android que baixa durante o workflow o código do RSDKv5 e de Sonic Mania. O README informa que o motor não está versionado neste repositório e que o APK ainda depende de uma compilação Android válida.

O host Android usa `org.rems.rsdkv5.RSDK`, que estende `GameActivity` e cria um `InputEnabledSurfaceView` para a renderização nativa. Os arquivos `VirtualControlsView.java` e `TouchModInstaller.java` são injetados no projeto upstream pelo script `scripts/patch_android.py`.

Por isso, um `<canvas>` HTML/JavaScript separado não substitui o renderizador do Sonic Mania. Para integrar uma interface HTML, seria necessário incorporá-la explicitamente ao app (por exemplo, em um WebView) e conectar seus comandos às APIs nativas do motor. As opções de FPS, CRT, suavização, pausa, remapeamento e áudio precisam alterar o motor real; não basta mudar apenas a aparência da interface.

## Material recebido e pendências

O arquivo `Mania Menu.md` recebido nesta conversa contém somente os textos “FPS 0”, o título “EDIÇÃO CLÁSSICAMANIA MENU”, as instruções de navegação, os títulos “Opções” e “Créditos”, os créditos e “Carregando…”. Ele não contém o HTML, CSS ou JavaScript descrito na solicitação.

**Este documento registra a especificação; não representa uma implementação funcional do menu no APK.** A integração no jogo depende do código-fonte efetivo do menu e da ligação das opções às APIs do motor RSDKv5.
