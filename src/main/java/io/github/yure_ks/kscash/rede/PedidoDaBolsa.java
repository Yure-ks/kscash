package io.github.yure_ks.kscash.rede;

import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/**
 * O que a KS Bolsa pede ao servidor. Não diz de qual conta: é a do telefone aberto, e o
 * servidor confere o acesso e a senha.
 *
 * @param pedido     código deste pedido; repetir o mesmo não negocia duas vezes
 * @param quantidade ações a comprar ou vender
 * @param limite     o máximo aceito pagar na compra, ou o mínimo aceito receber na venda
 */
public record PedidoDaBolsa(Acao acao, UUID pedido, String empresa, int quantidade, long limite,
                            String senha) {
    private static final int TAMANHO_DO_ID = 8;

    public enum Acao {
        ATUALIZAR, COMPRAR, VENDER
    }

    public static PedidoDaBolsa atualizar() {
        return new PedidoDaBolsa(Acao.ATUALIZAR, new UUID(0, 0), "", 0, 0, "");
    }

    public static PedidoDaBolsa comprar(UUID pedido, String empresa, int quantidade, long maximo,
                                        String senha) {
        return new PedidoDaBolsa(Acao.COMPRAR, pedido, empresa, quantidade, maximo, senha);
    }

    public static PedidoDaBolsa vender(UUID pedido, String empresa, int quantidade, long minimo,
                                       String senha) {
        return new PedidoDaBolsa(Acao.VENDER, pedido, empresa, quantidade, minimo, senha);
    }

    public void escrever(FriendlyByteBuf dados) {
        dados.writeEnum(acao);
        dados.writeUUID(pedido);
        dados.writeUtf(empresa, TAMANHO_DO_ID);
        dados.writeVarInt(quantidade);
        dados.writeLong(limite);
        dados.writeUtf(senha, 6);
    }

    public static PedidoDaBolsa ler(FriendlyByteBuf dados) {
        return new PedidoDaBolsa(dados.readEnum(Acao.class), dados.readUUID(),
                dados.readUtf(TAMANHO_DO_ID), dados.readVarInt(), dados.readLong(),
                dados.readUtf(6));
    }
}
