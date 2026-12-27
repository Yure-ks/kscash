package io.github.yure_ks.kscash.api;

import java.util.UUID;

/**
 * Devolve, no todo ou em parte, uma cobrança feita pelo mesmo mod.
 *
 * @param transacao o identificador devolvido quando a cobrança foi feita
 */
public record Estorno(Pedido pedido, UUID transacao, long valor, String motivo) {
}
