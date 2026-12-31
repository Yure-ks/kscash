package io.github.yure_ks.kscash.rede;

import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/**
 * O que aconteceu com um pedido do KSbank ou do caixa.
 *
 * @param erro       chave de tradução do que deu errado, ou vazio
 * @param tentativas quantas senhas ainda podem ser erradas
 * @param codigo     código da transação feita, para o comprovante
 * @param tick       quando foi feita
 * @param valor      quanto foi sacado ou depositado, em centavos
 * @param recusadas  quantas notas o depósito não aceitou
 * @param espera     segundos até poder enviar de novo, quando houve envios demais
 */
public record ResultadoDoBanco(UUID pedido, boolean ok, String erro, int tentativas,
                               String codigo, long tick, long valor, int recusadas,
                               long espera) {
    public static ResultadoDoBanco feito(UUID pedido, String codigo, long tick, long valor,
                                         int recusadas) {
        return new ResultadoDoBanco(pedido, true, "", 0, codigo, tick, valor, recusadas, 0);
    }

    public static ResultadoDoBanco falha(UUID pedido, String erro) {
        return new ResultadoDoBanco(pedido, false, erro, 0, "", 0, 0, 0, 0);
    }

    public void escrever(FriendlyByteBuf dados) {
        dados.writeUUID(pedido);
        dados.writeBoolean(ok);
        dados.writeUtf(erro, 64);
        dados.writeVarInt(tentativas);
        dados.writeUtf(codigo, 16);
        dados.writeVarLong(tick);
        dados.writeVarLong(valor);
        dados.writeVarInt(recusadas);
        dados.writeVarLong(espera);
    }

    public static ResultadoDoBanco ler(FriendlyByteBuf dados) {
        return new ResultadoDoBanco(dados.readUUID(), dados.readBoolean(), dados.readUtf(64),
                dados.readVarInt(), dados.readUtf(16), dados.readVarLong(), dados.readVarLong(),
                dados.readVarInt(), dados.readVarLong());
    }
}
