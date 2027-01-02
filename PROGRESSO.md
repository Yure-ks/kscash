# Progresso do KScash

Cada etapa só começa depois que a anterior for validada.

| Etapa | Entrega | Situação |
| --- | --- | --- |
| 1. Planejamento | Plano técnico | Validada |
| 2. Estrutura inicial | Projeto Forge e item Ks phone | Validada |
| 3. Núcleo financeiro e API | Dinheiro, livro-caixa e operações | Validada |
| 4. Persistência e contas | Gravação, cópias e comandos de saldo | Validada |
| 5. Telefone e apps | Tela inicial, senha e notificações | Validada |
| 6. KSbank | Saldo, transferências e extrato | Validada |
| 7. Cédulas e caixa | Notas, séries e bloco | Validada (com o ajuste 0.7.1) |
| 8. Bolsa e inflação | Mercado, carteira, gráficos e índice | Parte 1 (bolsa) aguardando validação; parte 2 (inflação) pendente |
| 9. KSMS | Mensagens | Pendente |
| 10. Documentação da API | Guia e mod de exemplo | Pendente |
| 11. Testes e otimização | Correções | Pendente |
| 12. Versão final | `.jar` e manual | Pendente |

## Etapa 2

**Implementado**

- Projeto Forge 1.20.1 (47.4.32), Java 17.
- Item Ks phone (antes chamado Telefone KS), com ícone próprio e aba no modo criativo.
- Textos em arquivos de tradução.
- Pastas da arquitetura (`api`, `nucleo`, `servidor`, `cliente`).
- Compilação automática no GitHub, com teste em servidor.

**Testado (compilação automática no GitHub, 27/12/2026)**

- O projeto compila com Forge 47.4.32 e Java 17, sem avisos no código do mod.
- Um servidor de teste carrega o mod e confirma que o item `kscash:telefone_ks` está registrado (1 de 1 teste aprovado).
- O `.jar` final contém o código, o ícone, o modelo, os textos e as informações do mod.

**Validado no jogo (27/12/2026)**

- O item apareceu corretamente.
- Nome do pacote Java (`io.github.yure_ks.kscash`) e licença (todos os direitos reservados) confirmados.
- A pedido, o nome exibido passou de "Telefone KS" para "Ks phone" (versão 0.2.1). O identificador `kscash:telefone_ks` não mudou.

**Limites atuais**

- O telefone ainda não faz nada ao ser usado; a tela chega na Etapa 5.
- Não há receita de fabricação nem entrega ao entrar no mundo; chegam na Etapa 5.

## Etapa 3

**Implementado**

- Dinheiro em centavos inteiros, com formatação e leitura de valores ("K$ 1.234,56").
- Livro-caixa: todo valor sai de uma conta e entra em outra; só a conta de emissão fica negativa.
- Operações: saldo inicial, transferência, cobrança, cobrança à distância (aprovar, recusar, cancelar, vencer), crédito com limite diário por mod, estorno, registro de venda, ajuste de administrador, extrato e indicadores.
- Proteções: pedido repetido não paga duas vezes; operações uma de cada vez; bloqueio se as contas não fecharem.
- API pública em `api`, com nomes em português, e avisos do Forge antes (cancelável) e depois.
- Uma economia por servidor ou mundo.

**Limites aprovados em 27/12/2026**

- Cobrança à distância vale 7 dias de Minecraft; até 20 pendentes por jogador.
- No máximo K$ 1.000.000.000,00 por operação.
- Um pedido que falhou também devolve a mesma resposta se repetido; para tentar de novo, o mod usa um código novo.

**Testado (27/12/2026, aqui e no GitHub)**

- 27 testes do núcleo, incluindo várias operações ao mesmo tempo e milhares de operações sorteadas sem criar nem sumir dinheiro.
- Os testes foram conferidos quebrando o código de propósito em 6 pontos: todas as falhas foram detectadas.
- 2 testes dentro de um servidor: o item registrado e a API com os avisos do Forge.

**Ainda não feito**

- A gravação e o uso dentro do jogo ficaram para a Etapa 4.
- Registro de apps de outros mods: previsto junto com o telefone (Etapa 5).
- Cotação e inflação na API: previstas junto com o cálculo (Etapa 8).

## Etapa 4

**Implementado (versão 0.4.0)**

- A economia inicia junto com o mundo ou servidor e é gravada com ele e quando um jogador sai.
- Arquivos em `<mundo>/kscash/`: `economia.json`, 5 cópias em `copias/`, histórico por mês (do calendário real) em `historico/`.
- Gravação em arquivo temporário, que depois substitui o antigo.
- A conta é aberta com K$ 100 na primeira entrada do jogador.
- Comandos `/kscash`: `saldo`, `adicionar`, `retirar`, `extrato`, `economia`, `conta migrar`, `teste criar`, `teste transferir`, `copias`, `restaurar`.
- Cada comando que muda a economia é anotado em `administracao.log`, inclusive os recusados.

**Decisões aprovadas em 27/12/2026**

- Arquivo danificado: o dinheiro fica congelado até um administrador restaurar uma cópia.
- Migração de conta: passa só o saldo antigo; o saldo inicial do nome novo é retirado.

**Testado (aqui e no GitHub)**

- 41 testes do núcleo e da gravação, incluindo reabrir, arquivo danificado, saldo adulterado, restauração e migração.
- 3 testes dentro de um servidor: item, API com avisos do Forge, e comandos com gravação e releitura.

**Validado no jogo (28/12/2026)**

- O usuário rodou o roteiro e informou que tudo funcionou.

**Limites e escolhas mantidos**

- Por 100 dias de Minecraft ficam guardados os pedidos (proteção contra repetição), as cobranças encerradas e as compras; no jogo, o extrato guarda os 200 movimentos mais recentes por conta. Depois disso, um estorno antigo pode ser recusado. O histórico mensal guarda tudo.
- `/kscash restaurar` só funciona com a economia bloqueada.
- Não há comando para apagar um jogador de teste; o dinheiro dele conta no total da economia.
- Blocos de comando e funções também podem usar `/kscash`, como outros comandos de administrador.

## Etapa 5

**Implementado (versão 0.5.0)**

- O Ks phone abre com o botão direito ou com a tecla M (trocável nos controles).
- Visual escuro: dia e hora, avisos, ícones dos apps, botões de voltar e início.
- Senha do banco de 4 a 6 números, criada só pelo dono e pedida uma vez a cada entrada no mundo. Três erros bloqueiam por 10 minutos e avisam o dono. A senha não é gravada como texto.
- Avisos no canto da tela, mesmo sem o telefone, e lista dos 30 mais recentes no telefone.
- Um telefone de graça na primeira entrada. Receita: 7 ferros em volta, 1 vidro no meio e 1 redstone embaixo.
- Telefone sem dono fica com quem usar primeiro. O de outra pessoa abre a conta dela, com a senha dela.
- Registro de apps (`api/cliente`), para apps de outros mods aparecerem no telefone.
- Comandos `/kscash conta redefinir <jogador>` e `/kscash restaurar senhas`.

**Decisões aprovadas em 28/12/2026**

- Visual escuro.
- Tecla M, além do botão direito.
- A receita acima.
- Avisos aparecem mesmo sem o telefone no inventário.

**Testado (29/12/2026, aqui e no GitHub)**

- 54 testes do núcleo e da gravação (13 novos, de senhas e avisos).
- 6 testes dentro de um servidor (3 novos: telefone e senha, receita, mensagens entre servidor e jogo).
- Fotos automáticas de 6 telas e do aviso, com dados de exemplo (`.github/workflows/telas.yml`). Elas mostraram dois textos cortados, já corrigidos.

**Validado no jogo (29/12/2026)**

- O usuário rodou o roteiro e informou que está tudo certo.

**Ainda não testado**

- Duas pessoas ao mesmo tempo em um servidor (só com jogadores simulados).

**Fica para depois**

- Saldo, transferências, extrato e aprovação de cobranças: Etapa 6.
- Girar a tela do telefone para ver gráficos: Etapa 8, junto com os gráficos.

**Limites**

- Em servidor offline-mode a senha viaja sem criptografia; o telefone avisa para não usar uma senha de verdade.
- Quem estiver com o seu telefone e errar três vezes bloqueia a conta por 10 minutos, inclusive para você, se ainda não tiver entrado. Mantido assim na validação.

## Etapa 6

**Implementado (versão 0.6.0)**

- KSbank no telefone: saldo, transferir, extrato, cobranças e minha conta.
- Transferência: lista de quem já entrou no mundo (conectados primeiro, com busca), valor, confirmação, senha e comprovante. Mensagem opcional de até 40 letras.
- Extrato com os filtros Tudo, Entrou e Saiu, e os detalhes de cada movimento.
- Cobranças para pagar (com senha) ou recusar.
- Troca de senha no KSbank, pedindo a atual (só o dono).
- Proteções: o servidor confere tudo; enquanto um pagamento está no caminho não dá para voltar e repetir; um pagamento sem resposta repetido usa o mesmo código; há um intervalo mínimo entre pedidos; envio sem saldo não fica registrado.
- Comando de teste `/kscash teste cobrar <jogador> <valor>`.

**Decisões aprovadas em 29/12/2026**

- Lista com busca para escolher quem recebe.
- Tela de confirmação e senha a cada envio ou pagamento.
- Mensagem opcional na transferência.
- Troca de senha no KSbank e, na Etapa 7, também no caixa.

**Testado (30/12/2026, aqui e no GitHub)**

- 59 testes do núcleo e da gravação (5 novos).
- 9 testes dentro de um servidor (3 novos: transferências e bloqueio, cobranças e troca de senha, mensagens do banco).
- Fotos automáticas de 22 telas. Elas mostraram a barra de baixo sumindo no extrato, já corrigida. A captura também confere que M e E não fecham o telefone durante a escrita e que não dá para sair com um pagamento no caminho.
- Uma revisão independente do código de dinheiro e senha apontou o risco de enviar duas vezes ao voltar durante o "Enviando...". Corrigido antes da entrega.

**Validado no jogo (30/12/2026)**

- O usuário rodou o roteiro e informou que está tudo certo.

**Ainda não testado**

- Duas pessoas ao mesmo tempo em um servidor.

**Fica para depois**

- Sacar, depositar e trocar a senha no caixa: Etapa 7.

**Limites**

- Se outra pessoa com o seu telefone errar a senha três vezes, você também não consegue enviar dinheiro por 10 minutos.
- O jogo mostra os 200 movimentos mais recentes de cada conta.
- Um jogo modificado, usando a própria senha, podia fazer muitas transferências de 1 centavo e aumentar o arquivo da economia. Decidido em 30/12/2026: o limite de envios da Etapa 7.

## Etapa 7

**Implementado (versão 0.7.0)**

- Caixa Eletrônico KS: bloco de 2 de altura, sem receita. Não quebra no modo sobrevivência, nem com explosões; o modo criativo quebra.
- Notas de K$ 1, 20, 50 e 100. Cada saque cria uma série, registrada no banco.
- No caixa: saldo, sacar, depositar (escolhendo as notas ou "Depositar tudo"), extrato, transferir e trocar a senha.
- Saque só de valores inteiros, com o menor número de notas, até K$ 5.000 por dia de Minecraft. Sem espaço no inventário, nada é debitado.
- Depois de 5 envios em 30 segundos, novos envios (telefone ou caixa) esperam 2 minutos.
- Notas copiadas, sem série ou inventadas não valem nada.
- O arquivo da economia mudou de formato: a 0.7.0 lê o da 0.6.0, mas a 0.6.0 não abre o novo.

**Decisões aprovadas em 30/12/2026**

- Só o administrador instala caixas (aba do criativo ou `/give`).
- Senha toda vez que o caixa é aberto, e de novo a cada saque ou envio. O depósito não pede de novo.
- Depósito por botões na tela.
- 5 envios em 30 segundos bloqueiam os envios por 2 minutos.

**Testado (31/12/2026 e 01/01/2027, aqui e no GitHub)**

- 79 testes do núcleo e da gravação (20 novos).
- 13 testes dentro de um servidor (4 novos: o bloco, saque e depósito, envios demais, mensagens do caixa).
- Fotos automáticas de 34 telas (12 novas, incluindo o bloco e as notas).
- Revisão independente do código de dinheiro: não achou forma de um jogo modificado criar ou duplicar dinheiro pela rede. Achou quatro falhas, já corrigidas:
  - Alguém saindo do servidor gravava os saldos sem os inventários; uma queda logo depois podia sumir com um saque. Agora, se notas se mexeram, o mundo é gravado junto.
  - Um erro de outro mod no meio de um depósito sumia com as notas. Agora elas voltam.
  - Uma falha no histórico impedia de gravar os saldos.
  - Migrar a conta zerava o limite de saque do dia.

**Validado no jogo (01/01/2027)**

- Resultado do teste: "100% correto".

**Ainda não testado**

- Duas pessoas ao mesmo tempo em um servidor.
- Uma queda de verdade do servidor.

**Limites**

- Quem tem modo criativo ou `/give` e vê a série da nota de outra pessoa pode fabricar uma igual e depositar antes; a original deixa de valer. Não cria dinheiro.
- Se o nome novo gastar os K$ 100 iniciais antes de uma migração de conta, eles não são recuperados (já era assim antes desta etapa).
- Uma queda do servidor no meio de uma gravação, ou com `/save-off` ligado, ainda pode sumir com um saque ou depósito recente.
- O limite de saque ainda não é configurável.
- O bloqueio de envios é esquecido se o servidor ou o mundo for reiniciado. Pagar cobranças não conta como envio.
- Nota destruída (lava, por exemplo) é dinheiro perdido.

## Ajuste 0.7.1 — cartão do caixa e fim do saldo inicial

Pedido em 01/01/2027, depois da validação da Etapa 7.

**Decisões**

- Contas novas começam com K$ 0. Quem já tinha saldo continua com ele.
- Dinheiro entra, por enquanto, só por comando de administrador (e, no futuro, por outros mods).
- No primeiro uso do caixa, o jogador recebe um cartão. O cartão é de acesso: não tem crédito, fatura nem limite.
- O caixa continua pedindo a senha. O cartão ou o Ks phone precisa estar na mão, e só serve para o dono.

**Implementado**

- Item Cartão KS, com tela que mostra a cabeça, o nickname e o número fictício.
- Cartão entregue depois da senha no primeiro uso; sem espaço no inventário, fica para a vez seguinte.
- 2ª via grátis no caixa, com senha; o cartão anterior é cancelado.
- Números válidos gravados em `cartoes.json`, na pasta do KScash no mundo. A migração de conta cancela o cartão do nome antigo.
- O valor dado a contas novas continua existindo nas regras, com o padrão em zero; a configuração dele ainda não foi feita.

**Testado (compilação automática no GitHub, 01/01/2027)**

- 83 testes do núcleo e 14 testes dentro de um servidor.
- Fotos das telas novas.

**Ainda não testado**

- A cabeça com a aparência de um jogador de verdade (as fotos usam a aparência padrão).

**Limites**

- Se o servidor cair logo depois de entregar um cartão, ele pode sumir do inventário; use o Ks phone e peça a 2ª via.
- Se o arquivo `cartoes.json` for danificado, os cartões são cancelados e entregues de novo no próximo uso do caixa. A senha continua protegendo a conta.
- Sem administrador ou outros mods, ninguém ganha dinheiro. Isso afeta a bolsa (Etapa 8), que precisa de saldo para comprar ações.

**Validado no jogo por você em 02/01/2027** ("Tudo ok").

## Etapa 8, parte 1 — KS Bolsa com gráficos

**Implementado (versão 0.8.0)**

- App KS Bolsa: lista de empresas, página de cada uma, gráfico (1 dia, 5 dias e tudo) com o telefone deitado, compra, venda, carteira, negócios e notícias.
- 8 empresas fictícias, com risco baixo, médio ou alto. O preço segue a tendência de cada uma, é puxado de volta para um valor justo e reage a notícias.
- Comprar sobe o preço e vender desce, pela mesma curva: dividir uma ordem não muda o total.
- Nenhuma empresa quebra: o preço fica entre 1/5 e 5 vezes o inicial.
- O servidor calcula o preço e confere a conta, a senha, o saldo e as ações. Pedido repetido não negocia duas vezes.
- `/kscash mercado` (ver, pausar, retomar, notícia) e o arquivo `bolsa.json`.
- O arquivo da economia passou para o formato 3: a 0.8.0 lê os anteriores, mas a 0.7 não abre o novo.

**Decisões aprovadas em 02/01/2027**

- A Etapa 8 sai em duas partes: primeiro a bolsa, depois a inflação.
- Risco moderado.
- Só ações inteiras, com 1% de corretagem.
- Confirmação e senha em cada compra e venda.

**Testado (02/01/2027, aqui e no GitHub)**

- 97 testes do núcleo e da gravação (14 novos).
- 16 testes dentro de um servidor (2 novos: compra e venda pelo telefone e o `bolsa.json`).
- Fotos automáticas das telas da bolsa. Elas mostraram um botão passando da borda e a quantidade encostando no preço, já corrigidos.
- Simulação de 1.000.000 de atualizações: comprar na alta para vender logo depois, ou em quedas curtas, dá prejuízo em média (cerca de 2%).
- Revisão do código de dinheiro feita pelo próprio assistente. A revisão por um segundo agente não rodou (limite de uso).

**Ainda não testado**

- Jogo de verdade, por você.
- Duas pessoas negociando ao mesmo tempo em um servidor.

**Limites**

- Quem compra barato (até 90% do preço inicial) e espera voltar ao preço inicial ganha cerca de 10% a 12% por operação, na simulação. Não é garantido e pode demorar bastante.
- Não há limite de ações por jogador; há 1.000 por ordem e 100.000 por empresa.
- O gráfico guarda os últimos 240 preços (12 dias de Minecraft no ritmo padrão).
- A inflação ainda não existe: é a parte 2.
