package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.KSCash;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Pagamentos que ainda não tiveram resposta. Se a pessoa fechar o telefone e repetir o
 * mesmo pagamento, ele vai com o mesmo código, e o servidor não paga duas vezes.
 */
@Mod.EventBusSubscriber(modid = KSCash.MOD_ID, value = Dist.CLIENT)
public final class PedidosSemResposta {
    private static final Map<String, UUID> PEDIDOS = new HashMap<>();

    /** O código deste pagamento: o mesmo até o servidor dizer o que aconteceu. */
    static UUID codigo(String pagamento) {
        return PEDIDOS.computeIfAbsent(pagamento, p -> UUID.randomUUID());
    }

    static void respondido(UUID pedido) {
        PEDIDOS.values().remove(pedido);
    }

    @SubscribeEvent
    public static void aoSairDoMundo(ClientPlayerNetworkEvent.LoggingOut evento) {
        PEDIDOS.clear();
    }

    private PedidosSemResposta() {
    }
}
