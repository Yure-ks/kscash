package io.github.yure_ks.kscash.nucleo;

import io.github.yure_ks.kscash.api.IdConta;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Proteção contra muitos envios seguidos: o 5º envio em 30 segundos passa e, depois
 * dele, a conta fica 2 minutos sem poder enviar. Vale o tempo real, não o do jogo.
 * Fica na memória: reiniciar o servidor libera.
 */
public final class LimiteDeEnvios {
    public static final int MAXIMO = 5;
    public static final long JANELA_MS = 30_000;
    public static final long BLOQUEIO_MS = 120_000;

    private final LongSupplier relogio;
    private final Map<IdConta, Deque<Long>> recentes = new HashMap<>();
    private final Map<IdConta, Long> liberadaEm = new HashMap<>();

    /** @param relogio milissegundos que só aumentam */
    public LimiteDeEnvios(LongSupplier relogio) {
        this.relogio = relogio;
    }

    /** Quantos segundos faltam para a conta poder enviar de novo; 0 se já pode. */
    public synchronized long segundosDeEspera(IdConta conta) {
        Long fim = liberadaEm.get(conta);
        if (fim == null) {
            return 0;
        }
        long falta = fim - relogio.getAsLong();
        if (falta <= 0) {
            liberadaEm.remove(conta);
            return 0;
        }
        return (falta + 999) / 1000;
    }

    /** Anota um envio que foi feito. */
    public synchronized void anotar(IdConta conta) {
        long agora = relogio.getAsLong();
        Deque<Long> envios = recentes.computeIfAbsent(conta, c -> new ArrayDeque<>());
        envios.addLast(agora);
        while (agora - envios.getFirst() >= JANELA_MS) {
            envios.removeFirst();
        }
        if (envios.size() >= MAXIMO) {
            liberadaEm.put(conta, agora + BLOQUEIO_MS);
            recentes.remove(conta);
        }
    }
}
