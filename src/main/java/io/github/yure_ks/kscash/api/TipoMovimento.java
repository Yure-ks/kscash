package io.github.yure_ks.kscash.api;

public enum TipoMovimento {
    SALDO_INICIAL, TRANSFERENCIA, COBRANCA, CREDITO, ESTORNO, AJUSTE_ADMINISTRATIVO,
    /** Troca de conta feita por um administrador, quando o jogador muda de nome. */
    MIGRACAO
}
