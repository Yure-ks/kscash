package io.github.yure_ks.kscash.rede;

import io.github.yure_ks.kscash.KSCash;
import io.github.yure_ks.kscash.cliente.RecebedorDoCliente;
import io.github.yure_ks.kscash.servidor.ServicoTelefone;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** A conversa entre o telefone (cliente) e o servidor. */
public final class RedeKSCash {
    private static final String VERSAO = "1";
    public static final SimpleChannel CANAL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(KSCash.MOD_ID, "telefone"),
            () -> VERSAO, VERSAO::equals, VERSAO::equals);

    public static void registrar() {
        CANAL.messageBuilder(PedidoDoTelefone.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(PedidoDoTelefone::escrever)
                .decoder(PedidoDoTelefone::ler)
                .consumerMainThread(RedeKSCash::aoPedir)
                .add();
        CANAL.messageBuilder(RespostaDoTelefone.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RespostaDoTelefone::escrever)
                .decoder(RespostaDoTelefone::ler)
                .consumerMainThread(RedeKSCash::aoResponder)
                .add();
        CANAL.messageBuilder(AvisoNovo.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(AvisoNovo::escrever)
                .decoder(AvisoNovo::ler)
                .consumerMainThread(RedeKSCash::aoAvisar)
                .add();
    }

    public static void enviar(ServerPlayer jogador, Object mensagem) {
        CANAL.send(PacketDistributor.PLAYER.with(() -> jogador), mensagem);
    }

    private static void aoPedir(PedidoDoTelefone pedido, Supplier<NetworkEvent.Context> contexto) {
        ServerPlayer jogador = contexto.get().getSender();
        if (jogador != null) {
            ServicoTelefone.atual().ifPresent(servico -> servico.atender(jogador, pedido));
        }
    }

    private static void aoResponder(RespostaDoTelefone resposta,
                                    Supplier<NetworkEvent.Context> contexto) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> RecebedorDoCliente.receber(resposta));
    }

    private static void aoAvisar(AvisoNovo aviso, Supplier<NetworkEvent.Context> contexto) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RecebedorDoCliente.avisar(aviso));
    }

    private RedeKSCash() {
    }
}
