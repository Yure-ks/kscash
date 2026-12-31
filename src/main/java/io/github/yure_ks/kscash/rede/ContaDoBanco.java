package io.github.yure_ks.kscash.rede;

import io.github.yure_ks.kscash.api.TipoMovimento;
import net.minecraft.network.FriendlyByteBuf;

import java.util.List;
import java.util.UUID;

/**
 * Saldo, extrato e cobranças da conta aberta. O servidor só manda para quem digitou a
 * senha.
 */
public record ContaDoBanco(String nome, String codigo, long saldo, long disponivelParaSaque,
                           List<Linha> extrato, List<Pendente> cobrancas) {
    public static final int MAXIMO_DE_LINHAS = 200;
    public static final int MAXIMO_DE_COBRANCAS = 100;

    /**
     * @param valor positivo se entrou, negativo se saiu
     * @param outro nome da outra conta, ou vazio quando é o próprio sistema
     */
    public record Linha(TipoMovimento tipo, long tick, long valor, String outro, String motivo,
                        String codigo) {
    }

    /**
     * @param origem    nome do mod que cobrou
     * @param recebedor nome de quem recebe, ou vazio
     */
    public record Pendente(UUID id, long valor, String motivo, String origem, String recebedor,
                           long venceNoDia) {
    }

    public void escrever(FriendlyByteBuf dados) {
        dados.writeUtf(nome, 64);
        dados.writeUtf(codigo, 16);
        dados.writeLong(saldo);
        dados.writeLong(disponivelParaSaque);
        dados.writeCollection(extrato, (d, l) -> {
            d.writeEnum(l.tipo());
            d.writeVarLong(l.tick());
            d.writeLong(l.valor());
            d.writeUtf(l.outro(), 64);
            d.writeUtf(l.motivo(), 256);
            d.writeUtf(l.codigo(), 16);
        });
        dados.writeCollection(cobrancas, (d, c) -> {
            d.writeUUID(c.id());
            d.writeLong(c.valor());
            d.writeUtf(c.motivo(), 256);
            d.writeUtf(c.origem(), 128);
            d.writeUtf(c.recebedor(), 64);
            d.writeVarLong(c.venceNoDia());
        });
    }

    public static ContaDoBanco ler(FriendlyByteBuf dados) {
        String nome = dados.readUtf(64);
        String codigo = dados.readUtf(16);
        long saldo = dados.readLong();
        long disponivel = dados.readLong();
        List<Linha> extrato = Listas.ler(dados, MAXIMO_DE_LINHAS, d -> new Linha(
                d.readEnum(TipoMovimento.class), d.readVarLong(), d.readLong(), d.readUtf(64),
                d.readUtf(256), d.readUtf(16)));
        List<Pendente> cobrancas = Listas.ler(dados, MAXIMO_DE_COBRANCAS, d -> new Pendente(
                d.readUUID(), d.readLong(), d.readUtf(256), d.readUtf(128), d.readUtf(64),
                d.readVarLong()));
        return new ContaDoBanco(nome, codigo, saldo, disponivel, extrato, cobrancas);
    }
}
