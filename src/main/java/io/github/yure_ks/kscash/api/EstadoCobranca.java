package io.github.yure_ks.kscash.api;

import java.util.UUID;

/**
 * Situação de uma cobrança à distância.
 *
 * @param transacao preenchido quando foi paga; use-o para estornar
 */
public record EstadoCobranca(UUID id, SituacaoCobranca situacao, Cobranca cobranca, UUID transacao) {
}
