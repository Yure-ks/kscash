package io.github.yure_ks.kscash.api;

public enum TipoMovimento {
    SALDO_INICIAL, TRANSFERENCIA, COBRANCA, CREDITO, ESTORNO, AJUSTE_ADMINISTRATIVO,
    /** Troca de conta feita por um administrador, quando o jogador muda de nome. */
    MIGRACAO,
    /** Saldo que virou notas no caixa eletrônico. */
    SAQUE,
    /** Notas que voltaram a ser saldo no caixa eletrônico. */
    DEPOSITO,
    COMPRA_DE_ACOES,
    VENDA_DE_ACOES,
    CORRETAGEM,
    /** Acerto entre contas do sistema, do lucro ou prejuízo de uma venda de ações. */
    RESULTADO_DE_ACOES
}
