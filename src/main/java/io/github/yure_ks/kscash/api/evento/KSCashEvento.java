package io.github.yure_ks.kscash.api.evento;

import io.github.yure_ks.kscash.api.Operacao;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

import java.util.UUID;

/**
 * Avisos de movimento de dinheiro, publicados em {@code MinecraftForge.EVENT_BUS}.
 */
public abstract class KSCashEvento extends Event {
    private final Operacao operacao;

    protected KSCashEvento(Operacao operacao) {
        this.operacao = operacao;
    }

    public Operacao operacao() {
        return operacao;
    }

    /**
     * Antes de o dinheiro se mover. Cancelar impede a operação. Ela ainda pode falhar
     * depois deste aviso, por exemplo por falta de saldo.
     */
    @Cancelable
    public static class Antes extends KSCashEvento {
        public Antes(Operacao operacao) {
            super(operacao);
        }
    }

    /** Depois de o dinheiro se mover. */
    public static class Depois extends KSCashEvento {
        private final UUID transacao;

        public Depois(Operacao operacao, UUID transacao) {
            super(operacao);
            this.transacao = transacao;
        }

        public UUID transacao() {
            return transacao;
        }
    }
}
