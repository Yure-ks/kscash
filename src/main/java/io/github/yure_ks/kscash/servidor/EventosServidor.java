package io.github.yure_ks.kscash.servidor;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Os momentos do jogo que interessam ao KScash. Funciona no servidor dedicado e no
 * mundo de um jogador.
 */
public final class EventosServidor {
    @SubscribeEvent
    public void aoIniciar(ServerStartingEvent evento) {
        ServicoEconomia.iniciar(evento.getServer());
    }

    @SubscribeEvent
    public void aoParar(ServerStoppedEvent evento) {
        ServicoEconomia.parar();
    }

    /** Grava junto com o mundo. */
    @SubscribeEvent
    public void aoGravarMundo(LevelEvent.Save evento) {
        if (evento.getLevel() instanceof ServerLevel nivel && nivel.dimension() == Level.OVERWORLD) {
            ServicoEconomia.atual().ifPresent(ServicoEconomia::salvar);
        }
    }

    @SubscribeEvent
    public void aoEntrar(PlayerEvent.PlayerLoggedInEvent evento) {
        if (evento.getEntity() instanceof ServerPlayer jogador) {
            ServicoEconomia.atual().ifPresent(servico -> {
                servico.registrar(jogador);
                if (jogador.hasPermissions(2)) {
                    servico.economia().motivoDoBloqueio().ifPresent(motivo -> jogador
                            .sendSystemMessage(Component.translatable("kscash.bloqueado", motivo)));
                }
            });
        }
    }

    @SubscribeEvent
    public void aoSair(PlayerEvent.PlayerLoggedOutEvent evento) {
        ServicoEconomia.atual().ifPresent(ServicoEconomia::salvar);
    }

    @SubscribeEvent
    public void aoRegistrarComandos(RegisterCommandsEvent evento) {
        Comandos.registrar(evento.getDispatcher());
    }
}
