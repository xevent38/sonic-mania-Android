# Sonic Mania Android

Port Android baseado na decompilação comunitária de Sonic Mania e no motor nativo RSDKv5.

## Menu ClassicMania antes do jogo

A interface visual vem de `assets/mania_menu.html`, exibida localmente em um WebView pela Activity `Launcher`. A classe Java `ClassicMenu` liga os botões do HTML às ações Android por uma ponte JavaScript controlada.

- Menu de título, opções e créditos usa a arte, CSS e navegação do arquivo Mania Menu HTML.
- Os botões HTML chamam a ponte Java `AndroidGame`: Jogar inicia o seletor/Activity real do Android, e as opções são salvas em `SharedPreferences` para o motor RSDK.
- Navegação por toque e teclado: setas/Enter/Esc, abas de Gráficos, Controles e Áudio, remapeamento de teclas e ajustes persistentes.
- O botão Jogar abre o seletor de pastas do Android na primeira vez. Selecione a pasta principal do Sonic Mania, onde fica `Data.rsdk`.
- O app salva a pasta e a permissão de acesso do Android; não precisa escolher novamente a cada abertura. Só será solicitado de novo se a permissão for removida ou a pasta mudar.
- Créditos: a tela HTML mostra o avatar público do GitHub de `xevent38`; tocar na foto abre o perfil e exibe “Feito com ChatGPT”.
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
- Contador FPS: habilita a sobreposição nativa dentro da partida.

## Build

O workflow `.github/workflows/build-android.yml` baixa o motor e o jogo, injeta as alterações Android/NDK e compila o APK para `arm64-v8a` e `armeabi-v7a`. Um APK só deve ser considerado pronto depois de o Gradle concluir e o app ser testado em aparelho.

## Base técnica e dados do jogo

- RSDKv5: https://github.com/RSDKModding/RSDKv5-Decompilation
- Sonic Mania Decompilation: https://github.com/RSDKModding/Sonic-Mania-Decompilation
- Guia de compilação: https://rsdkmodding.com/Guides/RSDKv5/Decompilation/Building/

Use apenas um `Data.rsdk` obtido de uma cópia legítima sua, no dispositivo. Não faça commit nem upload do datapack original para este repositório.
