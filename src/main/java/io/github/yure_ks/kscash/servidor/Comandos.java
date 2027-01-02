package io.github.yure_ks.kscash.servidor;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.Dinheiro;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Indicadores;
import io.github.yure_ks.kscash.api.Movimento;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resposta;
import io.github.yure_ks.kscash.api.Resultado;
import io.github.yure_ks.kscash.api.Transferencia;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.Mercado;
import io.github.yure_ks.kscash.nucleo.Relogio;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.function.ToIntBiFunction;

/** Os comandos {@code /kscash}, só para administradores (ou mundos com cheats). */
final class Comandos {
    private static final int LINHAS_DO_EXTRATO = 10;

    static void registrar(CommandDispatcher<CommandSourceStack> comandos) {
        comandos.register(Commands.literal("kscash")
                .requires(fonte -> fonte.hasPermission(2))
                .then(Commands.literal("saldo")
                        .executes(c -> executar(c, Comandos::saldoProprio))
                        .then(conta("jogador")
                                .executes(c -> executar(c, Comandos::saldo))))
                .then(Commands.literal("adicionar")
                        .then(conta("jogador").then(valor()
                                .executes(c -> registrando(c, (ctx, s) -> ajustar(ctx, s, 1))))))
                .then(Commands.literal("retirar")
                        .then(conta("jogador").then(valor()
                                .executes(c -> registrando(c, (ctx, s) -> ajustar(ctx, s, -1))))))
                .then(Commands.literal("extrato")
                        .then(conta("jogador")
                                .executes(c -> executar(c, Comandos::extrato))))
                .then(Commands.literal("economia")
                        .executes(c -> executar(c, Comandos::economia)))
                .then(Commands.literal("mercado")
                        .executes(c -> executar(c, Comandos::precos))
                        .then(Commands.literal("pausar")
                                .executes(c -> registrando(c, (ctx, s) -> pausar(ctx, s, true))))
                        .then(Commands.literal("retomar")
                                .executes(c -> registrando(c, (ctx, s) -> pausar(ctx, s, false))))
                        .then(Commands.literal("noticia")
                                .then(empresa()
                                        .then(Commands.literal("boa").executes(c -> registrando(c,
                                                (ctx, s) -> noticia(ctx, s, true))))
                                        .then(Commands.literal("ruim").executes(c -> registrando(c,
                                                (ctx, s) -> noticia(ctx, s, false)))))))
                .then(Commands.literal("conta")
                        .then(Commands.literal("redefinir")
                                .then(conta("jogador")
                                        .executes(c -> registrando(c, Comandos::redefinirSenha))))
                        .then(Commands.literal("migrar")
                                .then(conta("antigo").then(conta("novo")
                                        .executes(c -> executar(c, Comandos::previaDeMigracao))
                                        .then(Commands.literal("confirmar")
                                                .executes(c -> registrando(c, Comandos::migrar)))))))
                .then(Commands.literal("teste")
                        .then(Commands.literal("criar")
                                .then(Commands.argument("nome", StringArgumentType.word())
                                        .executes(c -> registrando(c, Comandos::criarTeste))))
                        .then(Commands.literal("transferir")
                                .then(conta("de").then(conta("para").then(valor()
                                        .executes(c -> registrando(c, Comandos::transferirTeste))))))
                        .then(Commands.literal("cobrar")
                                .then(conta("jogador").then(valor()
                                        .executes(c -> registrando(c, Comandos::cobrarTeste))))))
                .then(Commands.literal("copias")
                        .executes(c -> executar(c, Comandos::copias)))
                .then(Commands.literal("restaurar")
                        .then(Commands.literal("senhas")
                                .executes(c -> registrando(c, Comandos::restaurarSenhas)))
                        .then(Commands.argument("numero",
                                        IntegerArgumentType.integer(1, Armazenamento.COPIAS))
                                .executes(c -> registrando(c, Comandos::restaurar)))));
    }

    // ----- Comandos -----

    private static int saldoProprio(CommandContext<CommandSourceStack> c, ServicoEconomia s) {
        ServerPlayer jogador = c.getSource().getPlayer();
        if (jogador == null) {
            return falhar(c, Component.translatable("kscash.erro.so_jogador"));
        }
        return mostrarSaldo(c, s, IdConta.jogador(jogador.getUUID()),
                jogador.getGameProfile().getName());
    }

    private static int saldo(CommandContext<CommandSourceStack> c, ServicoEconomia s) {
        Optional<IdConta> conta = procurar(c, s, "jogador");
        return conta.isEmpty() ? 0
                : mostrarSaldo(c, s, conta.get(), texto(c, "jogador"));
    }

    private static int mostrarSaldo(CommandContext<CommandSourceStack> c, ServicoEconomia s,
                                    IdConta conta, String nome) {
        OptionalLong saldo = s.economia().saldo(conta);
        if (saldo.isEmpty()) {
            return falhar(c, Component.translatable("kscash.erro.sem_conta", nome));
        }
        return responder(c, Component.translatable("kscash.saldo", nome,
                Dinheiro.formatar(saldo.getAsLong())), false);
    }

    private static int ajustar(CommandContext<CommandSourceStack> c, ServicoEconomia s,
                               int sinal) {
        Optional<IdConta> conta = procurar(c, s, "jogador");
        OptionalLong valor = lerValor(c);
        if (conta.isEmpty() || valor.isEmpty()) {
            return 0;
        }
        Resposta resposta = s.economia().ajustar(conta.get(), sinal * valor.getAsLong(),
                c.getSource().getTextName(), "Ajuste do administrador");
        if (!resposta.sucesso()) {
            return falhar(c, motivo(resposta.resultado()));
        }
        return responder(c, Component.translatable(
                sinal > 0 ? "kscash.adicionado" : "kscash.retirado",
                Dinheiro.formatar(valor.getAsLong()), texto(c, "jogador"),
                Dinheiro.formatar(s.economia().saldo(conta.get()).orElse(0))), true);
    }

    private static int extrato(CommandContext<CommandSourceStack> c, ServicoEconomia s) {
        Optional<IdConta> conta = procurar(c, s, "jogador");
        if (conta.isEmpty()) {
            return 0;
        }
        Economia economia = s.economia();
        responder(c, Component.translatable("kscash.extrato.titulo", texto(c, "jogador")), false);
        List<Movimento> movimentos = economia.historico(conta.get(), LINHAS_DO_EXTRATO);
        if (movimentos.isEmpty()) {
            return responder(c, Component.translatable("kscash.extrato.vazio"), false);
        }
        for (Movimento m : movimentos) {
            long dia = m.tick() / Relogio.TICKS_POR_DIA;
            String valor = (m.valor() > 0 ? "+" : "") + Dinheiro.formatar(m.valor());
            Optional<String> outro = Optional.ofNullable(m.contraparte())
                    .flatMap(economia::nomeDe);
            responder(c, outro.isPresent()
                    ? Component.translatable("kscash.extrato.linha_com", dia, valor, m.motivo(),
                    outro.get())
                    : Component.translatable("kscash.extrato.linha", dia, valor, m.motivo()), false);
        }
        return 1;
    }

    private static int economia(CommandContext<CommandSourceStack> c, ServicoEconomia s) {
        Economia economia = s.economia();
        boolean fecha = economia.conferir();
        Indicadores hoje = economia.indicadoresDeHoje();
        responder(c, Component.translatable("kscash.economia.titulo", economia.numeroDeContas(),
                Dinheiro.formatar(hoje.emCirculacao())), false);
        responder(c, Component.translatable("kscash.economia.hoje",
                Dinheiro.formatar(hoje.saldoInicial()), Dinheiro.formatar(hoje.criado()),
                Dinheiro.formatar(hoje.removido()), Dinheiro.formatar(hoje.vendas())), false);
        return responder(c, fecha
                ? Component.translatable("kscash.economia.ok")
                : Component.translatable("kscash.bloqueado",
                economia.motivoDoBloqueio().orElse("")), false);
    }

    private static int precos(CommandContext<CommandSourceStack> c, ServicoEconomia s) {
        Mercado.Painel painel = s.economia().painelDaBolsa(IdConta.EMISSAO);
        responder(c, Component.translatable(painel.pausada()
                ? "kscash.mercado.pausado" : "kscash.mercado.aberto"), false);
        for (Mercado.Cotacao cotacao : painel.cotacoes()) {
            responder(c, Component.translatable("kscash.mercado.linha", cotacao.id(),
                    cotacao.nome(), Dinheiro.formatar(cotacao.preco())), false);
        }
        return 1;
    }

    private static int pausar(CommandContext<CommandSourceStack> c, ServicoEconomia s,
                              boolean pausar) {
        if (!s.economia().pausarMercado(pausar)) {
            return falhar(c, Component.translatable("kscash.mercado.sem_mudanca"));
        }
        return responder(c, Component.translatable(
                pausar ? "kscash.mercado.pausado" : "kscash.mercado.aberto"), true);
    }

    private static int noticia(CommandContext<CommandSourceStack> c, ServicoEconomia s,
                               boolean boa) {
        String id = texto(c, "empresa").toUpperCase(Locale.ROOT);
        return s.economia().noticiaNoMercado(id, boa)
                ? responder(c, Component.translatable("kscash.mercado.noticia_criada", id), true)
                : falhar(c, Component.translatable("kscash.mercado.sem_empresa", id));
    }

    private static int previaDeMigracao(CommandContext<CommandSourceStack> c,
                                        ServicoEconomia s) {
        Optional<IdConta> antiga = procurar(c, s, "antigo");
        Optional<IdConta> nova = destinoDaMigracao(c, s);
        if (antiga.isEmpty() || nova.isEmpty()) {
            return 0;
        }
        OptionalLong resultado = s.economia().previaDeMigracao(antiga.get(), nova.get());
        if (resultado.isEmpty()) {
            return falhar(c, motivo(Resultado.PEDIDO_INVALIDO));
        }
        String de = texto(c, "antigo");
        String para = texto(c, "novo");
        return responder(c, Component.translatable("kscash.migrar.previa", de, para,
                Dinheiro.formatar(resultado.getAsLong()),
                "/kscash conta migrar " + de + " " + para + " confirmar"), false);
    }

    private static int migrar(CommandContext<CommandSourceStack> c, ServicoEconomia s) {
        Optional<IdConta> antiga = procurar(c, s, "antigo");
        Optional<IdConta> nova = destinoDaMigracao(c, s);
        if (antiga.isEmpty() || nova.isEmpty()) {
            return 0;
        }
        Resposta resposta = s.economia().migrar(antiga.get(), nova.get(),
                c.getSource().getTextName());
        if (!resposta.sucesso()) {
            return falhar(c, motivo(resposta.resultado()));
        }
        s.salvarComInventarios();
        ServicoTelefone.atual().ifPresent(t -> t.migrar(antiga.get().uuid(), nova.get().uuid()));
        return responder(c, Component.translatable("kscash.migrar.feito", texto(c, "antigo"),
                texto(c, "novo"),
                Dinheiro.formatar(s.economia().saldo(nova.get()).orElse(0))), true);
    }

    private static int criarTeste(CommandContext<CommandSourceStack> c, ServicoEconomia s) {
        String nome = texto(c, "nome");
        Resposta resposta = s.economia().criarContaDeTeste(nome);
        if (!resposta.sucesso()) {
            return falhar(c, motivo(resposta.resultado()));
        }
        long saldo = s.economia().saldo(IdConta.jogador(resposta.id())).orElse(0);
        return responder(c, Component.translatable("kscash.teste.criado", nome,
                Dinheiro.formatar(saldo)), true);
    }

    private static int transferirTeste(CommandContext<CommandSourceStack> c, ServicoEconomia s) {
        Optional<IdConta> de = procurar(c, s, "de");
        Optional<IdConta> para = procurar(c, s, "para");
        OptionalLong valor = lerValor(c);
        if (de.isEmpty() || para.isEmpty() || valor.isEmpty()) {
            return 0;
        }
        // Para mexer só entre jogadores reais não existe comando.
        if (!s.economia().ehTeste(de.get()) && !s.economia().ehTeste(para.get())) {
            return falhar(c, Component.translatable("kscash.erro.sem_teste"));
        }
        Resposta resposta = s.economia().transferir(new Transferencia(
                new Pedido("kscash", UUID.randomUUID().toString()), de.get(), para.get(),
                valor.getAsLong(), "Transferência de teste"));
        if (!resposta.sucesso()) {
            return falhar(c, motivo(resposta.resultado()));
        }
        return responder(c, Component.translatable("kscash.transferido",
                Dinheiro.formatar(valor.getAsLong()), texto(c, "de"), texto(c, "para")), true);
    }

    /** Cria uma cobrança como um mod faria, para testar a aprovação no KSbank. */
    private static int cobrarTeste(CommandContext<CommandSourceStack> c, ServicoEconomia s) {
        Optional<IdConta> conta = procurar(c, s, "jogador");
        OptionalLong valor = lerValor(c);
        if (conta.isEmpty() || valor.isEmpty()) {
            return 0;
        }
        Resposta resposta = s.economia().criarCobranca(new Cobranca(
                new Pedido("kscash_teste", UUID.randomUUID().toString()), conta.get(),
                valor.getAsLong(), null, "Cobrança de teste"));
        if (!resposta.sucesso()) {
            return falhar(c, motivo(resposta.resultado()));
        }
        return responder(c, Component.translatable("kscash.teste.cobranca",
                Dinheiro.formatar(valor.getAsLong()), texto(c, "jogador")), true);
    }

    private static int copias(CommandContext<CommandSourceStack> c, ServicoEconomia s) {
        List<Armazenamento.Copia> copias = s.copias();
        if (copias.isEmpty()) {
            return responder(c, Component.translatable("kscash.copias.nenhuma"), false);
        }
        for (Armazenamento.Copia copia : copias) {
            responder(c, copia.problema() == null
                    ? Component.translatable("kscash.copias.boa", copia.numero(), copia.gravadaEm())
                    : Component.translatable("kscash.copias.ruim", copia.numero(),
                    copia.gravadaEm(), copia.problema()), false);
        }
        return 1;
    }

    private static int restaurar(CommandContext<CommandSourceStack> c, ServicoEconomia s) {
        int numero = IntegerArgumentType.getInteger(c, "numero");
        String recusa = s.restaurar(numero);
        return recusa == null
                ? responder(c, Component.translatable("kscash.restaurado", numero), true)
                : falhar(c, Component.translatable("kscash.restaurar.falhou", recusa));
    }

    private static int redefinirSenha(CommandContext<CommandSourceStack> c, ServicoEconomia s) {
        Optional<IdConta> conta = procurar(c, s, "jogador");
        Optional<ServicoTelefone> telefone = ServicoTelefone.atual();
        if (conta.isEmpty() || telefone.isEmpty()) {
            return 0;
        }
        String nome = texto(c, "jogador");
        return telefone.get().redefinirSenha(conta.get().uuid())
                ? responder(c, Component.translatable("kscash.senha.redefinida", nome), true)
                : falhar(c, Component.translatable("kscash.senha.nao_tem", nome));
    }

    private static int restaurarSenhas(CommandContext<CommandSourceStack> c, ServicoEconomia s) {
        Optional<ServicoTelefone> telefone = ServicoTelefone.atual();
        if (telefone.isEmpty()) {
            return falhar(c, Component.translatable("kscash.inativo"));
        }
        String recusa = telefone.get().restaurarSenhas();
        return recusa == null
                ? responder(c, Component.translatable("kscash.senhas.restauradas"), true)
                : falhar(c, Component.translatable("kscash.restaurar.falhou", recusa));
    }

    // ----- Apoio -----

    private static int executar(CommandContext<CommandSourceStack> c,
                                ToIntBiFunction<CommandContext<CommandSourceStack>,
                                        ServicoEconomia> comando) {
        Optional<ServicoEconomia> servico = ServicoEconomia.atual();
        return servico.isEmpty()
                ? falhar(c, Component.translatable("kscash.inativo"))
                : comando.applyAsInt(c, servico.get());
    }

    /** Para os comandos que mudam a economia: executa e anota quem usou. */
    private static int registrando(CommandContext<CommandSourceStack> c,
                                   ToIntBiFunction<CommandContext<CommandSourceStack>,
                                           ServicoEconomia> comando) {
        return executar(c, (ctx, servico) -> {
            int resultado = comando.applyAsInt(ctx, servico);
            String digitado = ctx.getInput();
            servico.anotar(ctx.getSource().getTextName(),
                    digitado.startsWith("/") ? digitado.substring(1) : digitado, resultado > 0);
            return resultado;
        });
    }

    /** Argumento com o nome de uma conta, sugerindo também quem está desconectado. */
    private static RequiredArgumentBuilder<CommandSourceStack, String> conta(String argumento) {
        return Commands.argument(argumento, StringArgumentType.word())
                .suggests((c, sugestoes) -> SharedSuggestionProvider.suggest(
                        ServicoEconomia.atual().map(s -> s.economia().nomes()).orElse(List.of()),
                        sugestoes));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> empresa() {
        return Commands.argument("empresa", StringArgumentType.word())
                .suggests((c, sugestoes) -> SharedSuggestionProvider.suggest(
                        ServicoEconomia.atual()
                                .map(s -> s.economia().painelDaBolsa(IdConta.EMISSAO).cotacoes()
                                        .stream().map(Mercado.Cotacao::id).toList())
                                .orElse(List.of()),
                        sugestoes));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> valor() {
        return Commands.argument("valor", StringArgumentType.greedyString());
    }

    private static String texto(CommandContext<CommandSourceStack> c, String argumento) {
        return StringArgumentType.getString(c, argumento);
    }

    private static Optional<IdConta> procurar(CommandContext<CommandSourceStack> c,
                                              ServicoEconomia s, String argumento) {
        Optional<IdConta> conta = s.economia().procurarPorNome(texto(c, argumento));
        if (conta.isEmpty()) {
            falhar(c, Component.translatable("kscash.erro.sem_conta", texto(c, argumento)));
        }
        return conta;
    }

    /** O destino também pode ser uma conta já migrada: o jogador voltou ao nome antigo. */
    private static Optional<IdConta> destinoDaMigracao(CommandContext<CommandSourceStack> c,
                                                       ServicoEconomia s) {
        String nome = texto(c, "novo");
        Optional<IdConta> conta = s.economia().procurarPorNome(nome)
                .or(() -> s.economia().procurarEncerradaPorNome(nome));
        if (conta.isEmpty()) {
            falhar(c, Component.translatable("kscash.erro.sem_conta", nome));
        }
        return conta;
    }

    private static OptionalLong lerValor(CommandContext<CommandSourceStack> c) {
        OptionalLong valor = Dinheiro.ler(texto(c, "valor"));
        if (valor.isEmpty() || valor.getAsLong() == 0) {
            falhar(c, Component.translatable("kscash.erro.valor", texto(c, "valor")));
            return OptionalLong.empty();
        }
        return valor;
    }

    private static Component motivo(Resultado resultado) {
        return Component.translatable("kscash.resultado." + resultado.name().toLowerCase(Locale.ROOT));
    }

    private static int responder(CommandContext<CommandSourceStack> c, Component mensagem,
                                 boolean avisarOutrosAdministradores) {
        c.getSource().sendSuccess(() -> mensagem, avisarOutrosAdministradores);
        return 1;
    }

    private static int falhar(CommandContext<CommandSourceStack> c, Component mensagem) {
        c.getSource().sendFailure(mensagem);
        return 0;
    }

    private Comandos() {
    }
}
