package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import io.github.yure_ks.kscash.rede.ResultadoDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.UUID;

/** Confirma antes de recusar uma cobrança. */
final class BancoRecusa extends PaginaDoTelefone implements EsperaResultado {
    private static final int SIM = 112;
    private static final int NAO = 140;

    private final ContaDoBanco.Pendente cobranca;
    private final UUID pedido = UUID.randomUUID();
    private boolean esperando;

    BancoRecusa(ContaDoBanco.Pendente cobranca) {
        this.cobranca = cobranca;
    }

    @Override
    public Component titulo() {
        return Component.translatable("kscash.banco.cobranca");
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;
        int meio = x + largura / 2;

        int linhaY = Desenho.paragrafo(g, fonte,
                Component.translatable("kscash.banco.recusar_pergunta"), x, y + 20, largura, 3,
                Desenho.TEXTO, true) + 8;
        Desenho.grande(g, fonte, TextosDoBanco.dinheiro(cobranca.valor()), meio, linhaY, largura,
                Desenho.TEXTO);
        Desenho.paragrafo(g, fonte, Component.literal(cobranca.motivo()), x, linhaY + 20, largura,
                3, Desenho.APAGADO, true);
        Toque.botao(g, fonte, Component.translatable("kscash.banco.sim_recusar"), x, y + SIM,
                largura, 22, mouseX, mouseY, TextosDoBanco.SAIDA);
        Toque.botao(g, fonte, Component.translatable("kscash.banco.voltar"), x, y + NAO, largura,
                20, mouseX, mouseY, Desenho.TEXTO);
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        TelaDoTelefone tela = (TelaDoTelefone) telefone;
        int x = telefone.esquerda() + 4;
        int largura = telefone.largura() - 8;
        if (Toque.dentro(mouseX, mouseY, x, telefone.topo() + SIM, largura, 22)) {
            if (!esperando) {
                esperando = true;
                tela.pedir(PedidoDoBanco.recusar(pedido, cobranca.id()));
            }
            return true;
        }
        if (Toque.dentro(mouseX, mouseY, x, telefone.topo() + NAO, largura, 20)) {
            if (!esperando) {
                telefone.voltar();
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean esperando() {
        return esperando;
    }

    @Override
    public void resultado(TelaDoTelefone tela, ResultadoDoBanco resultado) {
        if (!resultado.pedido().equals(pedido)) {
            return;
        }
        tela.voltarAoApp();
        tela.abrir(resultado.ok()
                ? BancoRecibo.sucesso("kscash.banco.recusada", null,
                List.of(Component.literal(cobranca.motivo())))
                : BancoRecibo.falha(resultado.erro()));
    }
}
