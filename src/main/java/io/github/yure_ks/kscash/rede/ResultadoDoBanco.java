package io.github.yure_ks.kscash.rede;

import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/**
 * O que aconteceu com um pedido do KSbank.
 *
 * @param erro       chave de tradução do que deu errado, ou vazio
 * @param tentativas quantas senhas ainda podem ser erradas
 * @param codigo     código da transação feita, para o comprovante
 * @param tick       quando foi feita
 */
public record ResultadoDoBanco(UUID pedido, boolean ok, String erro, int tentativas,
                               String codigo, long tick) {
    public void escrever(FriendlyByteBuf dados) {
        dados.writeUUID(pedido);
        dados.writeBoolean(ok);
        dados.writeUtf(erro, 64);
        dados.writeVarInt(tentativas);
        dados.writeUtf(codigo, 16);
        dados.writeVarLong(tick);
    }

    public static ResultadoDoBanco ler(FriendlyByteBuf dados) {
        return new ResultadoDoBanco(dados.readUUID(), dados.readBoolean(), dados.readUtf(64),
                dados.readVarInt(), dados.readUtf(16), dados.readVarLong());
    }
}
