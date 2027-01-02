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
    private static final String VERSAO = "5";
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
        CANAL.messageBuilder(PedidoDoBanco.class, 3, NetworkDirection.PLAY_TO_SERVER)
                .encoder(PedidoDoBanco::escrever)
                .decoder(PedidoDoBanco::ler)
                .consumerMainThread(RedeKSCash::aoPedirAoBanco)
                .add();
        CANAL.messageBuilder(ContaDoBanco.class, 4, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ContaDoBanco::escrever)
                .decoder(ContaDoBanco::ler)
                .consumerMainThread(RedeKSCash::aoReceberConta)
                .add();
        CANAL.messageBuilder(Destinatarios.class, 5, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Destinatarios::escrever)
                .decoder(Destinatarios::ler)
                .consumerMainThread(RedeKSCash::aoReceberPessoas)
                .add();
        CANAL.messageBuilder(ResultadoDoBanco.class, 6, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ResultadoDoBanco::escrever)
                .decoder(ResultadoDoBanco::ler)
                .consumerMainThread(RedeKSCash::aoReceberResultado)
                .add();
        CANAL.messageBuilder(PedidoDoCaixa.class, 7, NetworkDirection.PLAY_TO_SERVER)
                .encoder(PedidoDoCaixa::escrever)
                .decoder(PedidoDoCaixa::ler)
                .consumerMainThread(RedeKSCash::aoPedirAoCaixa)
                .add();
        CANAL.messageBuilder(RespostaDoCaixa.class, 8, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(RespostaDoCaixa::escrever)
                .decoder(RespostaDoCaixa::ler)
                .consumerMainThread(RedeKSCash::aoReceberDoCaixa)
                .add();
        CANAL.messageBuilder(PedidoDaBolsa.class, 9, NetworkDirection.PLAY_TO_SERVER)
                .encoder(PedidoDaBolsa::escrever)
                .decoder(PedidoDaBolsa::ler)
                .consumerMainThread(RedeKSCash::aoPedirABolsa)
                .add();
        CANAL.messageBuilder(PainelDaBolsa.class, 10, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PainelDaBolsa::escrever)
                .decoder(PainelDaBolsa::ler)
                .consumerMainThread(RedeKSCash::aoReceberDaBolsa)
                .add();
    }

    private static void aoPedirABolsa(PedidoDaBolsa pedido,
                                      Supplier<NetworkEvent.Context> contexto) {
        ServerPlayer jogador = contexto.get().getSender();
        if (jogador != null) {
            ServicoTelefone.atual()
                    .ifPresent(servico -> servico.bolsa().atender(jogador, pedido));
        }
    }

    private static void aoReceberDaBolsa(PainelDaBolsa painel,
                                         Supplier<NetworkEvent.Context> contexto) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RecebedorDoCliente.bolsa(painel));
    }

    private static void aoPedirAoCaixa(PedidoDoCaixa pedido,
                                       Supplier<NetworkEvent.Context> contexto) {
        ServerPlayer jogador = contexto.get().getSender();
        if (jogador != null) {
            ServicoTelefone.atual()
                    .ifPresent(servico -> servico.caixa().atender(jogador, pedido));
        }
    }

    private static void aoReceberDoCaixa(RespostaDoCaixa resposta,
                                         Supplier<NetworkEvent.Context> contexto) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> RecebedorDoCliente.caixa(resposta));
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

    private static void aoPedirAoBanco(PedidoDoBanco pedido,
                                       Supplier<NetworkEvent.Context> contexto) {
        ServerPlayer jogador = contexto.get().getSender();
        if (jogador != null) {
            ServicoTelefone.atual()
                    .ifPresent(servico -> servico.banco().atender(jogador, pedido));
        }
    }

    private static void aoReceberConta(ContaDoBanco conta,
                                       Supplier<NetworkEvent.Context> contexto) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RecebedorDoCliente.conta(conta));
    }

    private static void aoReceberPessoas(Destinatarios pessoas,
                                         Supplier<NetworkEvent.Context> contexto) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> RecebedorDoCliente.pessoas(pessoas));
    }

    private static void aoReceberResultado(ResultadoDoBanco resultado,
                                           Supplier<NetworkEvent.Context> contexto) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> RecebedorDoCliente.resultado(resultado));
    }

    private RedeKSCash() {
    }
}
