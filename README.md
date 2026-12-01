# Sonic Mania Android

Port Android baseado na decompilação comunitária de Sonic Mania e no motor nativo RSDKv5.

## Integração ClassicMania

A interface ClassicMania é carregada localmente em um Android WebView transparente sobre a superfície nativa do RSDKv5. O menu não substitui o jogo por um canvas ou simulador: **Jogar** libera o motor real, que continua responsável pela lógica e renderização de Sonic Mania.

- Menu inicial: Jogar, Opções e Créditos.
- Menu de pausa: Continuar, Opções e Voltar ao menu inicial.
- Navegação por toque, teclado e Gamepad API do WebView; gameplay segue usando a entrada nativa do RSDK/Paddleboat.
- Botão MENU nos controles virtuais; MODS e START são preservados.
- Configurações da interface guardadas em `localStorage` do WebView.

## Opções ligadas ao motor nativo

- Contador FPS: leitura da ponte JNI `nativeGetFPS()`, baseada em trocas de buffer EGL/Swappy concluídas, não na animação do navegador.
- Limite FPS: ajusta o pacing do loop RSDK e o intervalo de troca Swappy (30, 60, 120 ou livre).
- CRT e suavização: selecionam shaders RSDK no thread de renderização.
- Música e efeitos: escalas separadas no mixer de áudio nativo.
- Controles: remapeamento das teclas físicas do Android para as ações do jogo.
- Tamanho do xadrez: altera o padrão visual do menu; não altera a resolução interna do jogo.

O menu de pausa usa o estado de pausa do motor e pausa os canais de áudio. O contador de FPS na tela de jogo vem do renderizador nativo.

## Estado da compilação

A compilação Android **#69** concluiu com sucesso no GitHub Actions e publicou um APK no Release privado. A compilação **#70** contém a revisão para aplicar shaders somente no thread de renderização e está sendo validada separadamente. Uma compilação bem-sucedida não substitui teste manual no aparelho; FPS observado e compatibilidade dependem do dispositivo.

## Base técnica

- RSDKv5: https://github.com/RSDKModding/RSDKv5-Decompilation
- Sonic Mania Decompilation: https://github.com/RSDKModding/Sonic-Mania-Decompilation
- Guia de compilação: https://rsdkmodding.com/Guides/RSDKv5/Decompilation/Building/

O workflow baixa o motor, o jogo e os submódulos durante a compilação. O código-fonte upstream não é copiado para este repositório.

## Dados do jogo

Use apenas um `Data.rsdk` obtido de uma cópia legítima sua, no dispositivo. Não faça commit nem upload do datapack original para este repositório. A decompilação não é compatível com o datapack da versão Netflix Games.

## Build

O workflow `.github/workflows/build-android.yml` prepara Android SDK/NDK, aplica os scripts de integração e compila APKs para `arm64-v8a` e `armeabi-v7a`. O APK é publicado nos Releases privados quando o job conclui com sucesso.

**Ainda é necessário instalar e testar no Android para confirmar o comportamento em execução real.**
