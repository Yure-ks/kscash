package io.github.yure_ks.kscash.servidor;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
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
        ServicoEconomia.atual().ifPresent(economia ->
                ServicoTelefone.iniciar(evento.getServer(), economia));
    }

    @SubscribeEvent
    public void aoParar(ServerStoppedEvent evento) {
        ServicoTelefone.parar();
        ServicoEconomia.parar();
    }

    @SubscribeEvent
    public void aoPassarOTempo(TickEvent.ServerTickEvent evento) {
        if (evento.phase == TickEvent.Phase.END) {
            ServicoEconomia.atual().ifPresent(ServicoEconomia::tique);
        }
    }

    /** Grava junto com o mundo. */
    @SubscribeEvent
    public void aoGravarMundo(LevelEvent.Save evento) {
        if (evento.getLevel() instanceof ServerLevel nivel && nivel.dimension() == Level.OVERWORLD) {
            ServicoEconomia.atual().ifPresent(ServicoEconomia::gravarComOMundo);
            ServicoTelefone.atual().ifPresent(ServicoTelefone::salvar);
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
                    servico.problemaDaBolsa().ifPresent(problema -> jogador.sendSystemMessage(
                            Component.translatable("kscash.bolsa.config_invalida", problema)));
                }
            });
            // Depois da conta aberta, para o aviso de boas-vindas vir primeiro.
            ServicoTelefone.atual().ifPresent(telefone -> telefone.jogadorEntrou(jogador));
        }
    }

    @SubscribeEvent
    public void aoSair(PlayerEvent.PlayerLoggedOutEvent evento) {
        ServicoEconomia.atual().ifPresent(ServicoEconomia::salvarComInventarios);
        ServicoTelefone.atual().ifPresent(telefone -> {
            telefone.salvar();
            telefone.jogadorSaiu(evento.getEntity().getUUID());
        });
    }

    @SubscribeEvent
    public void aoRegistrarComandos(RegisterCommandsEvent evento) {
        Comandos.registrar(evento.getDispatcher());
    }
}
