# Sonic Mania Android

Port Android baseado na decompilação comunitária de Sonic Mania e no motor nativo RSDKv5.

## Áudio do menu

- `assets/audio/som_botao_menu_limpo.mp3` é empacotado como `menu_click.mp3` e toca nos toques/seleções.
- `assets/audio/musica_eletronica_limpa.mp3` é empacotado como `menu_background.mp3`, toca em loop somente no menu e pode ser silenciado nas opções antes de iniciar a partida.
- Os volumes usam as opções Música e Efeitos já existentes.
- Os dois MP3s precisam estar nessa pasta para entrarem no APK.

## Menu ClassicMania antes do jogo

O menu é implementado integralmente em C++ no arquivo `ClassicMenuNative.cpp`: desenho, telas, animações, navegação, toque, teclado e lógica das opções. A classe Java `ClassicMenu` é somente um adaptador fino do Android Canvas/eventos e encaminha o botão Jogar ao Launcher.

- O menu C++ recria o visual azul/amarelo/vermelho, faixas inclinadas, fundo animado, seleção destacada e efeito CRT opcional.
- Telas C++: Jogar, Opções e Créditos. Jogar chama o seletor real de pasta e inicia o RSDK; não existe barra de carregamento falsa.
- Opções em quatro abas: vídeo, controles, áudio e interface. O menu oferece contador e cor do FPS, frequências de tela 60/90/120/144/165/240 Hz ou automático, escala gráfica, CRT/suavização, temas Xbox/PlayStation/Switch/Crash PS1/Luigi/Mario, modo D-pad/joystick, tamanho e posição dos grupos de controles, idioma PT/EN/ES, tamanho do texto, silêncio da música do menu e volumes de música/efeitos.
- A posição do D-pad e do grupo de botões é ajustável separadamente pelos eixos X/Y; os valores e o tamanho são persistidos nas preferências Android. O botão Voltar fica fixo na parte inferior da tela de opções.
- O tema escolhido (Crash PS1, Luigi ou Mario) muda o menu inteiro — fundo, faixas, botões e decoração desenhada no próprio menu — além das cores dos botões de toque na partida. A escolha fica salva junto com as outras opções e volta igual ao reabrir o app.
- Navegação por toque, setas, Enter e Esc. A tela de créditos mostra a foto pública do GitHub e abre o perfil ao tocar nela.
- O botão Jogar abre o seletor de pastas do Android na primeira vez. Selecione a pasta principal do Sonic Mania, onde fica `Data.rsdk`.
- O app salva a pasta e a permissão de acesso do Android; não precisa escolher novamente a cada abertura. Só será solicitado de novo se a permissão for removida ou a pasta mudar.
- Créditos: a tela C++ mostra o avatar público do GitHub de `xevent38`; tocar na foto abre o perfil e exibe “Feito com ChatGPT”.
- O botão Jogar fecha a tela do menu e inicia o jogo nativo.
- O menu não fica desenhado sobre a partida e não há menu de pausa sobre o jogo.

## O que permanece dentro do jogo

- Contador de FPS nativo, calculado a partir de trocas EGL/Swappy concluídas pelo renderizador.
- Controles virtuais posicionados conforme a referência: D-pad à esquerda; LB/RB na parte superior; Y/X/B/A e START à direita; MODS continua disponível.
- FPS real do motor em destaque amarelo no canto superior esquerdo da partida, com controle FPS ON/OFF separado.
- As opções feitas no menu são gravadas imediatamente em SharedPreferences e carregadas pela Activity RSDK antes de iniciar o motor. A visibilidade do FPS é lida diretamente do estado nativo do menu, enviada como extra ao abrir a Activity do jogo, gravada no armazenamento local e consultada novamente pelo HUD ao desenhar.

O menu pré-jogo guarda as opções no armazenamento privado do app. A Activity RSDK aplica essas configurações antes do início do motor.

## Opções ligadas ao motor

- Frequência da tela: solicita ao Android 60/90/120/144/165/240 Hz ou automático, limitada pelos modos que o aparelho realmente oferece. O loop de atualização do jogo e o pacing continuam em 60 Hz para preservar a velocidade e a física originais; selecionar uma tela de 90/120 Hz não significa que o jogo já renderize 90/120 FPS.
- Escala gráfica: ajusta o buffer Android de 0,5x a 2,0x; o sistema o compõe no tamanho físico da tela. A resolução lógica interna do Sonic Mania permanece original.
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
