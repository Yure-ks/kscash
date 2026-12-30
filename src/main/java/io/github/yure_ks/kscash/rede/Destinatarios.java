package io.github.yure_ks.kscash.rede;

import net.minecraft.network.FriendlyByteBuf;

import java.util.List;
import java.util.UUID;

/** Quem pode receber uma transferência. Os conectados vêm primeiro. */
public record Destinatarios(List<Pessoa> pessoas) {
    public static final int MAXIMO = 2000;

    public record Pessoa(UUID conta, String nome, boolean conectado, boolean teste) {
    }

    public void escrever(FriendlyByteBuf dados) {
        dados.writeCollection(pessoas, (d, p) -> {
            d.writeUUID(p.conta());
            d.writeUtf(p.nome(), 64);
            d.writeBoolean(p.conectado());
            d.writeBoolean(p.teste());
        });
    }

    public static Destinatarios ler(FriendlyByteBuf dados) {
        return new Destinatarios(Listas.ler(dados, MAXIMO, d -> new Pessoa(
                d.readUUID(), d.readUtf(64), d.readBoolean(), d.readBoolean())));
    }
}
