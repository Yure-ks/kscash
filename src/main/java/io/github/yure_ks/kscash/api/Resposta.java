package io.github.yure_ks.kscash.api;

import java.util.UUID;

/**
 * Resposta a um pedido.
 *
 * @param id identificador da transação (ou da cobrança criada); null se não houve sucesso
 */
public record Resposta(Resultado resultado, UUID id) {
    public static Resposta ok(UUID id) {
        return new Resposta(Resultado.SUCESSO, id);
    }

    public static Resposta falha(Resultado resultado) {
        return new Resposta(resultado, null);
    }

    public boolean sucesso() {
        return resultado == Resultado.SUCESSO;
    }
}
