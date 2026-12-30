package io.github.yure_ks.kscash.servidor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Ignora o mesmo pedido repetido pelo mesmo jogador num intervalo curto demais, para um
 * jogo modificado não pesar o servidor.
 */
final class Frequencia {
    private static final long INTERVALO = 150;

    private final Map<UUID, Map<Enum<?>, Long>> ultimas = new HashMap<>();

    boolean permitir(UUID jogador, Enum<?> pedido) {
        long agora = System.currentTimeMillis();
        Map<Enum<?>, Long> feitas = ultimas.computeIfAbsent(jogador, j -> new HashMap<>());
        Long anterior = feitas.get(pedido);
        if (anterior != null && agora - anterior < INTERVALO) {
            return false;
        }
        feitas.put(pedido, agora);
        return true;
    }

    void esquecer(UUID jogador) {
        ultimas.remove(jogador);
    }
}
