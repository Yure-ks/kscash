# KScash

Sistema bancário e econômico para Minecraft Java **1.20.1** com **Forge**. Será a base financeira de um conjunto de mods.

O estado de cada etapa está em [PROGRESSO.md](PROGRESSO.md).

## Baixar o mod compilado

1. Abra a aba **Actions** deste repositório (é preciso estar conectado ao GitHub).
2. Clique na compilação mais recente com o sinal verde ✅.
3. No fim da página, em **Artifacts**, baixe **kscash-mod**.
4. Extraia o `.zip`. Dentro está o arquivo `.jar` do mod.

## Instalar

1. Instale o **Forge 47.4.32** para Minecraft 1.20.1 (versões 47.4 também servem).
2. Coloque o `.jar` na pasta `mods`.
3. Abra o jogo com o perfil do Forge.

No servidor, o mesmo `.jar` vai na pasta `mods` do servidor **e** na de cada jogador.

## Abrir no IntelliJ IDEA

1. Tenha o **JDK 17** instalado.
2. Em **File > Open**, escolha a pasta do projeto e espere o Gradle terminar (a primeira vez demora).
3. Para gerar o `.jar`, rode a tarefa `build`. O arquivo final fica em `build/libs`, **sem** `unobfuscated` no nome.

## Licença

Todos os direitos reservados.
