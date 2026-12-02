# Sonic Mania Android

Port Android baseado na decompilação comunitária de Sonic Mania e no motor nativo RSDKv5.

## Menu ClassicMania antes do jogo

O menu HTML/CSS/JavaScript é mostrado pela Activity Android `Launcher`, antes de iniciar a Activity de jogo `RSDK`.

- Menu inicial: Jogar, Opções e Créditos.
- Opções com abas Gráficos, Controles e Áudio.
- Navegação por toque, teclado e gamepad compatível com a Gamepad API do WebView.
- O botão Jogar fecha a tela do menu e inicia o jogo nativo.
- O menu não fica desenhado sobre a partida e não há menu de pausa sobre o jogo.

## O que permanece dentro do jogo

- Contador de FPS nativo, calculado a partir de trocas EGL/Swappy concluídas pelo renderizador.
- Controle virtual original, incluindo D-pad, ABXY, START e MODS.
- Um pequeno controle FPS ON/OFF para mostrar ou ocultar o contador durante a partida.

O menu pré-jogo guarda as opções no armazenamento privado do app. A Activity RSDK aplica essas configurações antes do início do motor.

## Opções ligadas ao motor

- Limite de FPS: ajusta o pacing do loop RSDK e o intervalo Swappy (30, 60, 120 ou livre).
- CRT/suavização: seleciona shaders nativos RSDK no renderizador.
- Música e efeitos: escalas separadas no mixer nativo.
- Controles: remapeamento de teclas físicas para as ações do jogo.
- Contador FPS: habilita a sobreposição nativa dentro da partida.
- Tamanho do xadrez: altera o padrão visual do próprio menu; não muda a resolução interna do jogo.

## Build

O workflow `.github/workflows/build-android.yml` baixa o motor e o jogo, injeta as alterações Android/NDK e compila o APK para `arm64-v8a` e `armeabi-v7a`. Um APK só deve ser considerado pronto depois de o Gradle concluir e o app ser testado em aparelho.

## Base técnica e dados do jogo

- RSDKv5: https://github.com/RSDKModding/RSDKv5-Decompilation
- Sonic Mania Decompilation: https://github.com/RSDKModding/Sonic-Mania-Decompilation
- Guia de compilação: https://rsdkmodding.com/Guides/RSDKv5/Decompilation/Building/

Use apenas um `Data.rsdk` obtido de uma cópia legítima sua, no dispositivo. Não faça commit nem upload do datapack original para este repositório.
