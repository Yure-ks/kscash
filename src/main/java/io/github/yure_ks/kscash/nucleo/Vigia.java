package io.github.yure_ks.kscash.nucleo;

import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.Operacao;

import java.util.UUID;

/** Quem é avisado antes e depois de o dinheiro se mover. */
public interface Vigia {
    Vigia NENHUM = new Vigia() {
    };

    /** Devolver false cancela a operação. */
    default boolean permitir(Operacao operacao) {
        return true;
    }

    default void concluida(Operacao operacao, UUID transacao) {
    }

    /** Uma cobrança à distância passou a esperar a aprovação do pagador. */
    default void cobrancaCriada(Cobranca cobranca) {
    }
}
