package io.github.yure_ks.kscash.nucleo;

import io.github.yure_ks.kscash.api.IdConta;

/**
 * Uma conta de jogador e o nome dela.
 *
 * @param teste se é um jogador fictício criado por comando
 */
public record ContaNomeada(IdConta conta, String nome, boolean teste) {
}
