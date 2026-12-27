package io.github.yure_ks.kscash.api;

/**
 * Cobrança de um jogador.
 *
 * @param recebedor quem recebe o dinheiro, ou null para ele sair de circulação (loja do sistema)
 */
public record Cobranca(Pedido pedido, IdConta pagador, long valor, IdConta recebedor, String motivo) {
}
