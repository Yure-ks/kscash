package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.rede.AvisoNovo;
import io.github.yure_ks.kscash.rede.RedeKSCash;
import io.github.yure_ks.kscash.rede.RespostaDoTelefone;
import net.minecraft.client.Minecraft;

/** O que o cliente faz com o que chega do servidor. */
public final class RecebedorDoCliente {
    public static void receber(RespostaDoTelefone resposta) {
        Minecraft jogo = Minecraft.getInstance();
        if (jogo.screen instanceof TelaDoTelefone tela) {
            tela.atualizar(resposta.estado());
        } else if (resposta.abrir()) {
            jogo.setScreen(new TelaDoTelefone(resposta.estado(), RedeKSCash.CANAL::sendToServer));
        }
    }

    public static void avisar(AvisoNovo novo) {
        Minecraft jogo = Minecraft.getInstance();
        jogo.getToasts().addToast(new AvisoNaTela(novo.aviso()));
        if (jogo.screen instanceof TelaDoTelefone tela) {
            tela.novoAviso(novo.aviso());
        }
    }

    private RecebedorDoCliente() {
    }
}
