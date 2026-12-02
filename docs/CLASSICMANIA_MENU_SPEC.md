# Menu ClassicMania — fluxo pré-jogo

## Comportamento desejado

O menu ClassicMania aparece **antes** do Sonic Mania, dentro da Activity Android `Launcher`. Ao escolher **Jogar**, a tela do menu é fechada e o aplicativo inicia a Activity nativa `RSDK`.

O menu não é exibido sobre a partida e não funciona como menu de pausa. O jogo continua sendo renderizado e executado pelo motor nativo RSDKv5.

## Telas do menu pré-jogo

- Menu inicial: Jogar, Opções e Créditos.
- Opções: abas Gráficos, Controles e Áudio.
- Navegação: toque, teclado e gamepad suportado pelo WebView.
- Configurações persistidas em armazenamento local do WebView e SharedPreferences do Android.

O visual mantém o fundo xadrez animado, faixas diagonais, botões inclinados e filtro de linhas CRT. A interface é carregada localmente, sem depender de internet.

## O que aparece durante a partida

Somente os recursos nativos de gameplay continuam sobre o jogo:

- Contador de FPS lido por JNI e medido a partir de trocas de buffer EGL/Swappy concluídas.
- Controle FPS ON/OFF para mostrar/ocultar o contador.
- D-pad, ABXY, START e MODS existentes.

Não há WebView, botão MENU ou painel de pausa cobrindo a imagem do jogo.

## Opções aplicadas ao motor nativo

- Limite FPS: pacing do loop RSDK e intervalo Swappy.
- CRT/suavização: shaders integrados do renderizador RSDK.
- Áudio: volumes separados de música/streams e efeitos no mixer.
- Controles: teclas Android remapeadas para ações do jogo.
- FPS visível: preferência compartilhada entre a Launcher e a sobreposição nativa.

“Tamanho do xadrez” afeta somente o fundo do menu; não modifica a resolução do jogo.

## Arquivos principais

- `assets/mania_menu.html`: menu que aparece antes do jogo.
- `scripts/patch_classic_menu.py`: instala o WebView na Launcher e aplica as preferências ao RSDK.
- `VirtualControlsView.java`: mantém controles de gameplay e FPS; não contém o menu.
- `.github/workflows/build-android.yml`: executa o patch durante o build Android.

## Verificação

A compilação anterior #70 validou a integração com o menu como overlay. Esta revisão reposiciona o menu para a Launcher e remove o painel de gameplay. É necessário compilar novamente e testar no aparelho para verificar o comportamento completo.
