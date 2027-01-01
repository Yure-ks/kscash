package io.github.yure_ks.kscash.rede;

import io.github.yure_ks.kscash.nucleo.Cedulas;
import net.minecraft.network.FriendlyByteBuf;

import java.util.List;
import java.util.UUID;

/**
 * O que o KSbank e o caixa eletrônico pedem ao servidor. Não diz de qual conta sai o
 * dinheiro: é a do telefone aberto ou a de quem usa o caixa, e o servidor confere o acesso
 * e a senha.
 *
 * @param pedido  código deste pedido; repetir o mesmo não paga duas vezes
 * @param alvo    quem recebe (TRANSFERIR) ou a cobrança (PAGAR e RECUSAR)
 * @param texto   mensagem da transferência
 * @param noCaixa se o pedido veio do caixa eletrônico, e não do telefone
 * @param notas   quantas notas depositar de cada valor, na ordem de {@link Cedulas#VALORES}
 */
public record PedidoDoBanco(Acao acao, UUID pedido, UUID alvo, long valor, String texto,
                            String senha, String novaSenha, boolean noCaixa,
                            List<Integer> notas) {
    public static final int TAMANHO_DA_MENSAGEM = 40;
    private static final UUID NENHUM = new UUID(0, 0);

    public enum Acao {
        ATUALIZAR, DESTINATARIOS, TRANSFERIR, PAGAR, RECUSAR, TROCAR_SENHA, SACAR, DEPOSITAR,
        SEGUNDA_VIA
    }

    private static PedidoDoBanco novo(Acao acao, UUID pedido, UUID alvo, long valor, String texto,
                                      String senha, String novaSenha) {
        return new PedidoDoBanco(acao, pedido, alvo, valor, texto, senha, novaSenha, false,
                List.of());
    }

    public static PedidoDoBanco atualizar() {
        return novo(Acao.ATUALIZAR, NENHUM, NENHUM, 0, "", "", "");
    }

    public static PedidoDoBanco destinatarios() {
        return novo(Acao.DESTINATARIOS, NENHUM, NENHUM, 0, "", "", "");
    }

    public static PedidoDoBanco transferir(UUID pedido, UUID destino, long valor,
                                           String mensagem, String senha) {
        return novo(Acao.TRANSFERIR, pedido, destino, valor, mensagem, senha, "");
    }

    public static PedidoDoBanco pagar(UUID pedido, UUID cobranca, String senha) {
        return novo(Acao.PAGAR, pedido, cobranca, 0, "", senha, "");
    }

    public static PedidoDoBanco recusar(UUID pedido, UUID cobranca) {
        return novo(Acao.RECUSAR, pedido, cobranca, 0, "", "", "");
    }

    public static PedidoDoBanco trocarSenha(UUID pedido, String atual, String nova) {
        return novo(Acao.TROCAR_SENHA, pedido, NENHUM, 0, "", atual, nova);
    }

    public static PedidoDoBanco sacar(UUID pedido, long valor, String senha) {
        return new PedidoDoBanco(Acao.SACAR, pedido, NENHUM, valor, "", senha, "", true,
                List.of());
    }

    public static PedidoDoBanco depositar(UUID pedido, List<Integer> notas) {
        return new PedidoDoBanco(Acao.DEPOSITAR, pedido, NENHUM, 0, "", "", "", true,
                List.copyOf(notas));
    }

    /** Um cartão novo no lugar do anterior. */
    public static PedidoDoBanco segundaVia(UUID pedido, String senha) {
        return new PedidoDoBanco(Acao.SEGUNDA_VIA, pedido, NENHUM, 0, "", senha, "", true,
                List.of());
    }

    /** O mesmo pedido, feito pelo caixa eletrônico. */
    public PedidoDoBanco peloCaixa() {
        return new PedidoDoBanco(acao, pedido, alvo, valor, texto, senha, novaSenha, true, notas);
    }

    public void escrever(FriendlyByteBuf dados) {
        dados.writeEnum(acao);
        dados.writeUUID(pedido);
        dados.writeUUID(alvo);
        dados.writeLong(valor);
        dados.writeUtf(texto, TAMANHO_DA_MENSAGEM);
        dados.writeUtf(senha, 6);
        dados.writeUtf(novaSenha, 6);
        dados.writeBoolean(noCaixa);
        dados.writeCollection(notas, FriendlyByteBuf::writeVarInt);
    }

    public static PedidoDoBanco ler(FriendlyByteBuf dados) {
        return new PedidoDoBanco(dados.readEnum(Acao.class), dados.readUUID(), dados.readUUID(),
                dados.readLong(), dados.readUtf(TAMANHO_DA_MENSAGEM), dados.readUtf(6),
                dados.readUtf(6), dados.readBoolean(),
                Listas.ler(dados, Cedulas.VALORES.size(), FriendlyByteBuf::readVarInt));
    }
}
