package io.github.yure_ks.kscash.api;

/** Passa dinheiro de uma conta para outra. */
public record Transferencia(Pedido pedido, IdConta origem, IdConta destino, long valor, String motivo) {
}
