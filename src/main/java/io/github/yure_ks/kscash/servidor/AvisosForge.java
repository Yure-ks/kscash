package io.github.yure_ks.kscash.servidor;

import io.github.yure_ks.kscash.api.Operacao;
import io.github.yure_ks.kscash.api.evento.KSCashEvento;
import io.github.yure_ks.kscash.nucleo.Vigia;
import net.minecraftforge.common.MinecraftForge;

import java.util.UUID;

/** Publica os avisos do núcleo no barramento de eventos do Forge. */
public final class AvisosForge implements Vigia {
    @Override
    public boolean permitir(Operacao operacao) {
        boolean cancelada = MinecraftForge.EVENT_BUS.post(new KSCashEvento.Antes(operacao));
        return !cancelada;
    }

    @Override
    public void concluida(Operacao operacao, UUID transacao) {
        MinecraftForge.EVENT_BUS.post(new KSCashEvento.Depois(operacao, transacao));
    }
}
