# Progresso do KScash

Cada etapa só começa depois que a anterior for validada.

| Etapa | Entrega | Situação |
| --- | --- | --- |
| 1. Planejamento | Plano técnico | Validada |
| 2. Estrutura inicial | Projeto Forge e item Ks phone | Validada |
| 3. Núcleo financeiro e API | Dinheiro, livro-caixa e operações | Em andamento |
| 4. Persistência e contas | Gravação, cópias e comandos de saldo | Pendente |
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
