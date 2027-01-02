package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.rede.AvisoNovo;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.Destinatarios;
import io.github.yure_ks.kscash.rede.PainelDaBolsa;
import io.github.yure_ks.kscash.rede.RedeKSCash;
import io.github.yure_ks.kscash.rede.RespostaDoCaixa;
import io.github.yure_ks.kscash.rede.RespostaDoTelefone;
import io.github.yure_ks.kscash.rede.ResultadoDoBanco;
import net.minecraft.client.Minecraft;

/** O que o cliente faz com o que chega do servidor. */
public final class RecebedorDoCliente {
    public static void receber(RespostaDoTelefone resposta) {
        Minecraft jogo = Minecraft.getInstance();
        // Uma atualização do telefone não mexe no caixa, que também é uma TelaDoTelefone.
        if (jogo.screen instanceof TelaDoTelefone tela && !(tela instanceof TelaDoCaixa)) {
            tela.atualizar(resposta.estado());
        } else if (resposta.abrir()) {
            jogo.setScreen(new TelaDoTelefone(resposta.estado(), RedeKSCash.CANAL::sendToServer));
        }
    }

    public static void caixa(RespostaDoCaixa resposta) {
        Minecraft jogo = Minecraft.getInstance();
        if (resposta.tipo() == RespostaDoCaixa.Tipo.ABRIR) {
            jogo.setScreen(new TelaDoCaixa(resposta.estado(), RedeKSCash.CANAL::sendToServer));
        } else if (jogo.screen instanceof TelaDoCaixa tela) {
            if (resposta.tipo() == RespostaDoCaixa.Tipo.FECHAR) {
                jogo.setScreen(null);
            } else {
                tela.atualizar(resposta.estado());
            }
        }
    }

    public static void avisar(AvisoNovo novo) {
        Minecraft jogo = Minecraft.getInstance();
        jogo.getToasts().addToast(new AvisoNaTela(novo.aviso()));
        if (jogo.screen instanceof TelaDoTelefone tela) {
            tela.novoAviso(novo.aviso());
        }
    }

    public static void conta(ContaDoBanco conta) {
        if (Minecraft.getInstance().screen instanceof TelaDoTelefone tela) {
            tela.receber(conta);
        }
    }

    public static void bolsa(PainelDaBolsa dados) {
        if (Minecraft.getInstance().screen instanceof TelaDoTelefone tela) {
            tela.receber(dados);
        }
    }

    public static void pessoas(Destinatarios pessoas) {
        if (Minecraft.getInstance().screen instanceof TelaDoTelefone tela) {
            tela.receber(pessoas);
        }
    }

    public static void resultado(ResultadoDoBanco resultado) {
        // Deu certo ou o banco recusou o dinheiro: o próximo pagamento igual é outro.
        // Erro de senha não conta, porque o pedido anterior ainda pode estar no caminho.
        if (resultado.ok() || resultado.erro().startsWith("kscash.resultado.")) {
            PedidosSemResposta.respondido(resultado.pedido());
        }
        if (Minecraft.getInstance().screen instanceof TelaDoTelefone tela) {
            tela.receber(resultado);
        }
    }

    private RecebedorDoCliente() {
    }
}
