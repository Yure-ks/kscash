package io.github.yure_ks.kscash.nucleo;

/**
 * Limites da economia, em centavos e dias de Minecraft.
 */
public record RegrasEconomia(long saldoInicial, long limiteCreditoDiarioPorMod,
                             int validadeCobrancaEmDias, int maximoCobrancasPendentes,
                             long valorMaximoPorOperacao, long limiteSaqueDiario) {
    /**
     * Sem saldo inicial, para criar várias contas não render dinheiro; K$ 10.000 por mod por
     * dia; cobrança vale 7 dias, até 20 pendentes; saque de até K$ 5.000 por conta por dia.
     */
    public static RegrasEconomia padrao() {
        return new RegrasEconomia(0, 1_000_000, 7, 20, 100_000_000_000L, 500_000);
    }

    /** As mesmas regras, com outro valor dado às contas novas. */
    public RegrasEconomia comSaldoInicial(long centavos) {
        return new RegrasEconomia(centavos, limiteCreditoDiarioPorMod, validadeCobrancaEmDias,
                maximoCobrancasPendentes, valorMaximoPorOperacao, limiteSaqueDiario);
    }
}
