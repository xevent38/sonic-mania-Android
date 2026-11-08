# Sonic Mania Android (privado)

Projeto de preparação para compilar a decompilação comunitária de Sonic Mania para Android usando o motor RSDKv5.

## Estado atual

- Repositório privado do proprietário.
- Ainda não contém código-fonte do motor nem um APK compilado.
- O APK Android não é distribuído pronto pelo projeto upstream; a documentação atual descreve uma compilação Android pelo projeto Android/NDK.
- Este repositório guarda somente scripts, documentação e configurações próprias. Não envie aqui executáveis, DLLs, nem o datapack original do jogo.

## Base técnica

Projeto upstream: https://github.com/RSDKModding/Sonic-Mania-Decompilation

Guia de compilação: https://rsdkmodding.com/Guides/RSDKv5/Decompilation/Building/

O projeto upstream depende de submódulos. A clonagem deve ser recursiva; baixar somente o ZIP não inclui os submódulos necessários.

## Dados do jogo

Use apenas um `Data.rsdk` obtido de uma cópia legítima sua, no dispositivo. Não faça commit nem upload do arquivo para este repositório. A decompilação não é compatível com o datapack da versão Netflix Games.

## Recursos planejados

- Controles táteis configuráveis (layouts visuais Xbox, PlayStation e Switch).
- Controles Bluetooth e gamepads Android.
- Teclado e mouse.
- Gerenciador de mods compatíveis.
- Contador de FPS do jogo.
- Perfil inicial de desempenho para aparelho com 8 GB de RAM; FPS real depende de CPU/GPU e do motor.

## Próximos passos técnicos

1. Integrar o código upstream e seus submódulos respeitando as licenças.
2. Preparar as dependências Android exigidas pelo RSDKv5 (incluindo libogg e libtheora).
3. Configurar o projeto Android/NDK e validar a compilação em CI.
4. Integrar o datapack localmente no aparelho sem armazená-lo no GitHub.
5. Implementar e testar controles, mods e medição de FPS no motor real.

**Não considere este repositório um APK pronto.** Só marque uma versão como instalável depois de uma compilação Android bem-sucedida e teste em dispositivo.
