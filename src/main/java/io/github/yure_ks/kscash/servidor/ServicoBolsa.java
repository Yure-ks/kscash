package io.github.yure_ks.kscash.servidor;

import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resposta;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.Mercado;
import io.github.yure_ks.kscash.rede.PainelDaBolsa;
import io.github.yure_ks.kscash.rede.PedidoDaBolsa;
import io.github.yure_ks.kscash.rede.RedeKSCash;
import io.github.yure_ks.kscash.rede.ResultadoDoBanco;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;
import java.util.UUID;

/**
 * As operações da KS Bolsa, feitas pelo telefone. Tudo é conferido aqui: se o jogador
 * entrou na conta e se a senha está certa; o preço quem calcula é o núcleo.
 */
public final class ServicoBolsa {
    private static final String MOD = "kscash";

    private final MinecraftServer servidor;
    private final Economia economia;
    private final ServicoTelefone telefone;
    private final Frequencia consultas = new Frequencia();

    ServicoBolsa(MinecraftServer servidor, Economia economia, ServicoTelefone telefone) {
        this.servidor = servidor;
        this.economia = economia;
        this.telefone = telefone;
    }

    public void atender(ServerPlayer jogador, PedidoDaBolsa p) {
        if (p.acao() == PedidoDaBolsa.Acao.ATUALIZAR) {
            if (consultas.permitir(jogador.getUUID(), p.acao())) {
                painel(jogador).ifPresentOrElse(
                        dados -> RedeKSCash.enviar(jogador, new PainelDaBolsa(dados)),
                        () -> telefone.reenviarEstado(jogador));
            }
            return;
        }
        if (!telefone.permitirTentativa(jogador.getUUID())) {
            RedeKSCash.enviar(jogador,
                    ResultadoDoBanco.falha(p.pedido(), "kscash.senha.erro.aguarde"));
            return;
        }
        Optional<ResultadoDoBanco> resultado = negociar(jogador, p);
        RedeKSCash.enviar(jogador, resultado.orElseGet(
                () -> ResultadoDoBanco.falha(p.pedido(), "kscash.banco.erro.sem_acesso")));
        painel(jogador).ifPresent(
                dados -> RedeKSCash.enviar(jogador, new PainelDaBolsa(dados)));
        // Depois de um bloqueio, ou sem acesso, a tela volta para a senha.
        if (resultado.map(r -> !r.ok()).orElse(true)) {
            telefone.reenviarEstado(jogador);
        }
    }

    /** Vazio se o jogador não entrou na conta. */
    public Optional<Mercado.Painel> painel(ServerPlayer jogador) {
        return telefone.contaLiberada(jogador)
                .map(conta -> economia.painelDaBolsa(IdConta.jogador(conta)));
    }

    /** Compra ou venda; vazio se o jogador não entrou na conta. */
    public Optional<ResultadoDoBanco> negociar(ServerPlayer jogador, PedidoDaBolsa p) {
        return telefone.contaLiberada(jogador).map(conta -> {
            Optional<ResultadoDoBanco> recusa = telefone.banco().semSenha(p.pedido(), conta,
                    telefone.conferirSenha(jogador, conta, p.senha()));
            if (recusa.isPresent()) {
                return recusa.get();
            }
            return executar(IdConta.jogador(conta), p);
        });
    }

    private ResultadoDoBanco executar(IdConta conta, PedidoDaBolsa p) {
        Pedido chave = new Pedido(MOD, conta.uuid() + ":" + p.pedido());
        boolean compra = p.acao() == PedidoDaBolsa.Acao.COMPRAR;
        Resposta resposta = compra
                ? economia.comprarAcoes(chave, conta, p.empresa(), p.quantidade(), p.limite())
                : economia.venderAcoes(chave, conta, p.empresa(), p.quantidade(), p.limite());
        if (!resposta.sucesso()) {
            return ResultadoDoBanco.falha(p.pedido(), ServicoBanco.chave(resposta.resultado()));
        }
        return ResultadoDoBanco.feito(p.pedido(), ServicoBanco.codigo(resposta.id()), agora(),
                total(conta, resposta.id(), compra), 0);
    }

    /**
     * O que saiu ou entrou nesta ordem, já com a corretagem. Vem do próprio registro, para
     * um pedido repetido mostrar o valor dele e não o do último negócio.
     */
    private long total(IdConta conta, UUID transacao, boolean compra) {
        int corretagem = economia.painelDaBolsa(conta).corretagem();
        return economia.historico(conta, 200).stream()
                .filter(m -> m.transacao().equals(transacao))
                .findFirst()
                .map(m -> Math.abs(m.valor()))
                .map(bruto -> compra ? bruto + Mercado.taxa(bruto, corretagem)
                        : bruto - Mercado.taxa(bruto, corretagem))
                .orElse(0L);
    }

    void jogadorSaiu(UUID jogador) {
        consultas.esquecer(jogador);
    }

    private long agora() {
        return servidor.overworld().getGameTime();
    }
}
