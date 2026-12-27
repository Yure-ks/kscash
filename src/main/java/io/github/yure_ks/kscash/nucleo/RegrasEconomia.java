package io.github.yure_ks.kscash.nucleo;

/**
 * Limites da economia, em centavos e dias de Minecraft.
 */
public record RegrasEconomia(long saldoInicial, long limiteCreditoDiarioPorMod,
                             int validadeCobrancaEmDias, int maximoCobrancasPendentes,
                             long valorMaximoPorOperacao) {
    /** K$ 100 iniciais; K$ 10.000 por mod por dia; cobrança vale 7 dias, até 20 pendentes. */
    public static RegrasEconomia padrao() {
        return new RegrasEconomia(10_000, 1_000_000, 7, 20, 100_000_000_000L);
    }
}
