package io.github.yure_ks.kscash.rede;

import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/**
 * O que o KSbank pede ao servidor. Não diz de qual conta sai o dinheiro: é a do telefone
 * aberto, e o servidor confere o acesso e a senha.
 *
 * @param pedido código deste pedido; repetir o mesmo não paga duas vezes
 * @param alvo   quem recebe (TRANSFERIR) ou a cobrança (PAGAR e RECUSAR)
 * @param texto  mensagem da transferência
 */
public record PedidoDoBanco(Acao acao, UUID pedido, UUID alvo, long valor, String texto,
                            String senha, String novaSenha) {
    public static final int TAMANHO_DA_MENSAGEM = 40;
    private static final UUID NENHUM = new UUID(0, 0);

    public enum Acao { ATUALIZAR, DESTINATARIOS, TRANSFERIR, PAGAR, RECUSAR, TROCAR_SENHA }

    public static PedidoDoBanco atualizar() {
        return new PedidoDoBanco(Acao.ATUALIZAR, NENHUM, NENHUM, 0, "", "", "");
    }

    public static PedidoDoBanco destinatarios() {
        return new PedidoDoBanco(Acao.DESTINATARIOS, NENHUM, NENHUM, 0, "", "", "");
    }

    public static PedidoDoBanco transferir(UUID pedido, UUID destino, long valor,
                                           String mensagem, String senha) {
        return new PedidoDoBanco(Acao.TRANSFERIR, pedido, destino, valor, mensagem, senha, "");
    }

    public static PedidoDoBanco pagar(UUID pedido, UUID cobranca, String senha) {
        return new PedidoDoBanco(Acao.PAGAR, pedido, cobranca, 0, "", senha, "");
    }

    public static PedidoDoBanco recusar(UUID pedido, UUID cobranca) {
        return new PedidoDoBanco(Acao.RECUSAR, pedido, cobranca, 0, "", "", "");
    }

    public static PedidoDoBanco trocarSenha(UUID pedido, String atual, String nova) {
        return new PedidoDoBanco(Acao.TROCAR_SENHA, pedido, NENHUM, 0, "", atual, nova);
    }

    public void escrever(FriendlyByteBuf dados) {
        dados.writeEnum(acao);
        dados.writeUUID(pedido);
        dados.writeUUID(alvo);
        dados.writeLong(valor);
        dados.writeUtf(texto, TAMANHO_DA_MENSAGEM);
        dados.writeUtf(senha, 6);
        dados.writeUtf(novaSenha, 6);
    }

    public static PedidoDoBanco ler(FriendlyByteBuf dados) {
        return new PedidoDoBanco(dados.readEnum(Acao.class), dados.readUUID(), dados.readUUID(),
                dados.readLong(), dados.readUtf(TAMANHO_DA_MENSAGEM), dados.readUtf(6),
                dados.readUtf(6));
    }
}
