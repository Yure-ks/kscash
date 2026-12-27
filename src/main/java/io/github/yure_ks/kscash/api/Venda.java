package io.github.yure_ks.kscash.api;

/**
 * Registro de uma venda, para medir o consumo da economia. Não movimenta dinheiro.
 *
 * @param vendedor  pode ser null quando quem vende é o sistema
 * @param categoria o que foi vendido, como "veiculo" ou "comida"
 */
public record Venda(Pedido pedido, IdConta comprador, IdConta vendedor, long valor, String categoria) {
}
