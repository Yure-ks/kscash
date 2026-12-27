package io.github.yure_ks.kscash.api;

/** Criação de dinheiro por um mod, como um salário ou um prêmio. Tem limite diário por mod. */
public record Credito(Pedido pedido, IdConta destino, long valor, String motivo) {
}
