package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.KSCash;
import io.github.yure_ks.kscash.rede.PedidoDoTelefone;
import io.github.yure_ks.kscash.rede.RedeKSCash;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** A tecla que pede ao servidor para abrir o telefone guardado no inventário. */
@Mod.EventBusSubscriber(modid = KSCash.MOD_ID, value = Dist.CLIENT)
public final class AtalhoDoTelefone {
    @SubscribeEvent
    public static void aCadaTick(TickEvent.ClientTickEvent evento) {
        if (evento.phase != TickEvent.Phase.END) {
            return;
        }
        while (ClienteKSCash.TECLA.consumeClick()) {
            Minecraft jogo = Minecraft.getInstance();
            if (jogo.player != null && jogo.screen == null) {
                RedeKSCash.CANAL.sendToServer(
                        new PedidoDoTelefone(PedidoDoTelefone.Acao.ABRIR_PELO_ATALHO));
            }
        }
    }

    private AtalhoDoTelefone() {
    }
}
