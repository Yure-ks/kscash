package io.github.yure_ks.kscash.api;

/** O que aconteceu com um pedido. Só em SUCESSO algum dinheiro se moveu. */
public enum Resultado {
    SUCESSO,
    SALDO_INSUFICIENTE,
    CONTA_INEXISTENTE,
    /** Zero, negativo ou acima do máximo por operação. */
    VALOR_INVALIDO,
    /** Limite diário do mod, cobranças pendentes demais ou estorno maior que a cobrança. */
    LIMITE_EXCEDIDO,
    SEM_PERMISSAO,
    /** Faltam dados ou há dados errados no pedido. */
    PEDIDO_INVALIDO,
    /** O mesmo código de pedido já foi usado com outros dados. */
    PEDIDO_CONFLITANTE,
    /** Outro mod cancelou a operação no aviso "antes". */
    CANCELADA,
    NAO_ENCONTRADA,
    /** As contas não fecham; o KScash parou de movimentar dinheiro por segurança. */
    BLOQUEADO,
    /** Na bolsa, o preço passou do limite aceito por quem pediu. */
    PRECO_MUDOU,
    /** A conta não tem tantas ações para vender. */
    SEM_ACOES,
    /** A bolsa está pausada ou a empresa não está à venda. */
    BOLSA_FECHADA
}
