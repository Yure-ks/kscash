package io.github.yure_ks.kscash.api;

/**
 * Identifica um pedido de um mod. Repetir o mesmo pedido devolve a primeira resposta,
 * sem movimentar o dinheiro de novo.
 *
 * @param modId    o identificador do seu mod
 * @param idPedido um código único dentro do seu mod, como o número da compra
 */
public record Pedido(String modId, String idPedido) {
}
