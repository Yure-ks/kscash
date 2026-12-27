package io.github.yure_ks.kscash.api;

import java.util.UUID;

/**
 * Uma linha do extrato de uma conta.
 *
 * @param valor       positivo se entrou na conta, negativo se saiu
 * @param contraparte a outra conta, ou null quando é o próprio sistema
 * @param autor       o mod que pediu, "kscash" ou "admin:nome"
 */
public record Movimento(UUID transacao, TipoMovimento tipo, long tick, long valor,
                        IdConta contraparte, String autor, String motivo) {
}
