package io.github.yure_ks.kscash.rede;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Entrar na conta pelo caixa eletrônico, ou fechá-lo. O servidor sabe qual caixa este
 * jogador abriu; o dinheiro vai por {@link PedidoDoBanco}.
 */
public record PedidoDoCaixa(Acao acao, String senha) {
    public enum Acao { CRIAR_SENHA, ENTRAR, FECHAR }

    public void escrever(FriendlyByteBuf dados) {
        dados.writeEnum(acao);
        dados.writeUtf(senha, 6);
    }

    public static PedidoDoCaixa ler(FriendlyByteBuf dados) {
        return new PedidoDoCaixa(dados.readEnum(Acao.class), dados.readUtf(6));
    }
}
