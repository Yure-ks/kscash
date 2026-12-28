package io.github.yure_ks.kscash.nucleo;

import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.TipoMovimento;

import java.util.UUID;

/**
 * Um lançamento do livro-caixa. Todo valor sai de uma conta e entra em outra,
 * então a soma de todas as contas nunca muda.
 *
 * @param numero ordem em que aconteceu
 * @param autor  o mod que pediu, "kscash" ou "admin:nome"
 */
public record Transacao(long numero, UUID id, TipoMovimento tipo, long tick, IdConta de,
                        IdConta para, long valor, String autor, String motivo) {
}
