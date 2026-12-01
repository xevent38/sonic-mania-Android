# Menu ClassicMania — integração Android

## Como está integrado

A interface enviada em HTML/CSS/JavaScript foi adicionada como `assets/mania_menu.html`. O workflow a copia para os assets do projeto Android upstream. O aplicativo a exibe em um WebView transparente sobre a superfície de jogo do RSDKv5.

O jogo continua sendo executado pelo motor nativo C++/Android. A função `startGame()` não cria um canvas substituto: chama a ponte Android para despausar o RSDK e ocultar o WebView. O botão MENU nos controles virtuais reabre a tela de pausa.

## Telas

- Menu inicial: Jogar, Opções e Créditos.
- Opções com abas Gráficos, Controles e Áudio.
- Pausa: Continuar, Opções e Voltar ao menu inicial.
- Navegação por toque, teclado e Gamepad API do WebView.

O visual mantém o fundo xadrez animado, faixas diagonais, botões inclinados e filtro de linhas CRT. A fonte externa foi removida para que o menu funcione offline.

## Integrações nativas

- **FPS:** `AndroidGame.getFPS()` consulta JNI `nativeGetFPS()`. A medição vem das trocas EGL/Swappy concluídas no renderizador Android; não é o FPS do WebView. A sobreposição `VirtualControlsView` exibe o valor também durante o gameplay.
- **Limite de FPS:** altera `RenderDevice::CheckFPSCap()`/pacing e o intervalo Swappy do RSDK.
- **CRT/suavização:** seleciona os shaders nativos RSDK no thread de renderização.
- **Pausa:** sinaliza o loop RSDK para definir `engine.hardPause` e pausar/retomar áudio.
- **Áudio:** música/streams e efeitos são escalados separadamente no mixer nativo.
- **Controles:** a ponte grava remapeamentos e os aplica às teclas do teclado Android.

O jogo já tinha suporte nativo a gamepad via Paddleboat/RSDK; o menu usa a Gamepad API do WebView para navegação quando o Android WebView expõe o controle.

## Opções com escopo visual do menu

A opção “Tamanho do xadrez” altera o tamanho dos quadrados do fundo do menu. Ela não muda a resolução interna nem a escala de pixels do jogo. O Android permanece em tela cheia imersiva, como no host original.

## Arquivos alterados/adicionados

- `assets/mania_menu.html`: interface e navegação do menu.
- `VirtualControlsView.java`: botão MENU e contador FPS nativo, preservando MODS e START.
- `scripts/patch_classic_menu.py`: injeta o WebView e a ponte Java/JNI/C++ no RSDKv5 obtido pelo workflow.
- `.github/workflows/build-android.yml`: executa o novo script após o patch Android existente.

## Verificação

O build de CI #69 compilou e publicou o APK. O build #70 valida a revisão que aplica o shader no próprio thread de renderização. Ainda é necessário testar a instalação e o comportamento real em um aparelho Android; o sucesso do Gradle não comprova o funcionamento em todos os dispositivos.
