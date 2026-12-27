package io.github.yure_ks.kscash.api;

import java.util.Objects;
import java.util.UUID;

/** Identificador de uma conta. Para jogadores, use {@link #jogador(UUID)}. */
public record IdConta(TipoConta tipo, UUID uuid) {
    /** Origem do dinheiro novo e destino do dinheiro que sai de circulação. Fica negativa. */
    public static final IdConta EMISSAO = sistema(1);
    /** Dinheiro que está em forma de cédulas. */
    public static final IdConta NOTAS = sistema(2);
    /** Dinheiro aplicado na bolsa. */
    public static final IdConta INVESTIMENTOS = sistema(3);

    public IdConta {
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(uuid, "uuid");
    }

    public static IdConta jogador(UUID uuid) {
        return new IdConta(TipoConta.JOGADOR, uuid);
    }

    public boolean doSistema() {
        return tipo == TipoConta.SISTEMA;
    }

    private static IdConta sistema(int numero) {
        return new IdConta(TipoConta.SISTEMA, new UUID(0, numero));
    }
}
