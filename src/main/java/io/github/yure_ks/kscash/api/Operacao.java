package io.github.yure_ks.kscash.api;

/**
 * Descrição de um movimento de dinheiro, enviada nos avisos antes e depois.
 *
 * @param autor o mod que pediu, "kscash" ou "admin:nome"
 * @param origem de onde sai o dinheiro
 * @param destino para onde vai
 */
public record Operacao(TipoMovimento tipo, String autor, IdConta origem, IdConta destino,
                       long valor, String motivo) {
}
