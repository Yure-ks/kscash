# KScash

Sistema bancário e econômico para Minecraft Java **1.20.1** com **Forge**. Será a base financeira de um conjunto de mods.

O estado de cada etapa está em [PROGRESSO.md](PROGRESSO.md).

## Baixar o mod compilado

1. Abra a aba **Actions** deste repositório (é preciso estar conectado ao GitHub).
2. Clique na execução mais recente de **Compilar KScash** com o sinal verde ✅.
3. No fim da página, em **Artifacts**, baixe **kscash-mod**.
4. Extraia o `.zip`. Dentro está o arquivo `.jar` do mod.

## Instalar

1. Instale o **Forge 47.4.32** para Minecraft 1.20.1 (versões 47.4 também servem).
2. Coloque o `.jar` na pasta `mods`.
3. Abra o jogo com o perfil do Forge.

No servidor, o mesmo `.jar` vai na pasta `mods` do servidor **e** na de cada jogador.

## Usar o Ks phone

Cada jogador ganha um na primeira entrada. Abra com o botão direito ou com a tecla **M**. No primeiro acesso ao KSbank, crie uma senha de 4 a 6 números.

No KSbank você vê o saldo, envia dinheiro, consulta o extrato, paga ou recusa cobranças e troca a senha. A senha é pedida de novo a cada envio ou pagamento.

Para fabricar outro telefone, na bancada de trabalho:

| | | |
| --- | --- | --- |
| Ferro | Ferro | Ferro |
| Ferro | Vidro | Ferro |
| Ferro | Redstone | Ferro |

## Usar o Caixa Eletrônico KS

Só o administrador instala caixas: pegue na aba **KScash** do modo criativo, ou use `/give <jogador> kscash:caixa_eletronico`. Ele ocupa dois blocos de altura.

Abra com o botão direito e digite a senha do banco. Quem ainda não tem senha cria ali mesmo. No caixa dá para sacar, depositar, ver o extrato, transferir, trocar a senha e pedir a 2ª via do cartão.

No primeiro uso, depois da senha, o jogador recebe o **cartão KS**. Com o botão direito, o cartão mostra a cabeça do dono, o nickname e um número fictício. A partir daí, o caixa só abre com o cartão ou o Ks phone na mão, e só os do próprio dono. A senha continua sendo pedida. Perdeu o cartão? Use o Ks phone no caixa e peça a 2ª via, que é grátis e cancela o cartão anterior.

- O saque entrega notas de K$ 1, 20, 50 e 100 e vai até K$ 5.000 por dia de Minecraft.
- Só vale a nota que saiu de um saque. Cópias e notas criadas por comando são recusadas.
- Depois de 5 envios em 30 segundos, novos envios esperam 2 minutos.

## Usar a KS Bolsa

Abra o app **KS Bolsa** no Ks phone. Ele usa a mesma conta e a mesma senha do KSbank.

- São 8 empresas fictícias. Os preços mudam a cada minuto de jogo e só com alguém conectado.
- Toque numa empresa para ver o gráfico e toque no gráfico para ampliar (o telefone deita).
- Compra e venda são de ações inteiras, até 1.000 por vez, com 1% de corretagem em cada uma. O app pede confirmação e senha.
- Se o preço piorar mais de 1% entre a confirmação e a senha, nada é feito.
- Carteira, Negócios e Notícias mostram o que você tem, o que já fez e o que mexeu nos preços.

### Ajustar a bolsa

Na primeira abertura, o mundo ganha o arquivo `<mundo>/kscash/bolsa.json`, com o tempo entre as cotações, a corretagem e as empresas. Mudanças valem depois de fechar e abrir o mundo ou reiniciar o servidor. Se o arquivo tiver um erro, ele é mantido, a bolsa usa os valores padrão e o administrador é avisado ao entrar.

- Uma empresa retirada do arquivo fica com o preço parado: quem tem ações só pode vender.
- Ao mudar o `precoInicial` de uma empresa que já existe, o preço passa a caminhar para o valor novo. Se estiver abaixo de 1/5 ou acima de 5 vezes o novo valor, ele salta para o limite.

## De onde vem o dinheiro

Contas novas começam com K$ 0. Por enquanto, o dinheiro entra pelo comando `/kscash adicionar`; no futuro, também por outros mods.

## Comandos de administrador

Exigem operador no servidor ou "permitir comandos" no mundo de um jogador.

| Comando | O que faz |
| --- | --- |
| `/kscash saldo [jogador]` | Mostra o saldo |
| `/kscash adicionar <jogador> <valor>` | Cria dinheiro na conta |
| `/kscash retirar <jogador> <valor>` | Retira dinheiro da conta |
| `/kscash extrato <jogador>` | Últimos 10 movimentos |
| `/kscash economia` | Contas, total em circulação e conferência |
| `/kscash mercado` | Preços atuais da bolsa |
| `/kscash mercado pausar` e `retomar` | Fecha e reabre a bolsa |
| `/kscash mercado noticia <código> boa\|ruim` | Cria uma notícia que mexe no preço |
| `/kscash conta migrar <antigo> <novo>` | Passa a conta para o nome novo (pede confirmação) |
| `/kscash conta redefinir <jogador>` | Apaga a senha do banco; o jogador cria outra |
| `/kscash teste criar <nome>` | Cria um jogador fictício |
| `/kscash teste transferir <de> <para> <valor>` | Transfere, com pelo menos um jogador de teste |
| `/kscash teste cobrar <jogador> <valor>` | Cria uma cobrança, para testar o KSbank |
| `/kscash copias` | Lista as cópias de segurança |
| `/kscash restaurar <número>` | Volta a uma cópia, se a economia estiver bloqueada |
| `/kscash restaurar senhas` | Volta à cópia das senhas, se o arquivo estiver danificado |

## Abrir no IntelliJ IDEA

1. Tenha o **JDK 17** instalado.
2. Em **File > Open**, escolha a pasta do projeto e espere o Gradle terminar (a primeira vez demora).
3. Para gerar o `.jar`, rode a tarefa `build`. O arquivo final fica em `build/libs`, **sem** `unobfuscated` no nome.

## Licença

Todos os direitos reservados.
