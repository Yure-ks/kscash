# Progresso do KScash

Cada etapa só começa depois que a anterior for validada.

| Etapa | Entrega | Situação |
| --- | --- | --- |
| 1. Planejamento | Plano técnico | Validada |
| 2. Estrutura inicial | Projeto Forge e item Ks phone | Validada |
| 3. Núcleo financeiro e API | Dinheiro, livro-caixa e operações | Validada |
| 4. Persistência e contas | Gravação, cópias e comandos de saldo | Aguardando teste no jogo |
| 5. Telefone e apps | Tela inicial, senha e notificações | Pendente |
| 6. KSbank | Saldo, transferências e extrato | Pendente |
| 7. Cédulas e caixa | Notas, séries e bloco | Pendente |
| 8. Bolsa e inflação | Mercado, carteira, gráficos e índice | Pendente |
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

**Ainda não testado**

- Entrar e sair com um jogador de verdade e reabrir o mundo (teste do usuário).

**Limites e escolhas a confirmar**

- Por 100 dias de Minecraft ficam guardados os pedidos (proteção contra repetição), as cobranças encerradas e as compras; no jogo, o extrato guarda os 200 movimentos mais recentes por conta. Depois disso, um estorno antigo pode ser recusado. O histórico mensal guarda tudo.
- `/kscash restaurar` só funciona com a economia bloqueada.
- Não há comando para apagar um jogador de teste; o dinheiro dele conta no total da economia.
- Blocos de comando e funções também podem usar `/kscash`, como outros comandos de administrador.
