package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Tudo sobre um movimento do extrato. */
final class BancoMovimento extends PaginaDoTelefone {
    private final ContaDoBanco.Linha linha;

    BancoMovimento(ContaDoBanco.Linha linha) {
        this.linha = linha;
    }

    @Override
    public Component titulo() {
        return Component.translatable("kscash.banco.movimento");
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        int x = telefone.esquerda() + 6;
        int y = telefone.topo();
        int largura = telefone.largura() - 12;
        int meio = x + largura / 2;

        Desenho.grande(g, fonte, Component.literal(TextosDoBanco.comSinal(linha.valor())), meio,
                y + 8, largura, TextosDoBanco.cor(linha.valor()));
        int linhaY = Desenho.paragrafo(g, fonte, TextosDoBanco.tipo(linha), x, y + 28, largura, 2,
                Desenho.TEXTO, true) + 6;
        if (!linha.outro().isEmpty()) {
            linhaY = Desenho.paragrafo(g, fonte, Component.translatable(
                            linha.valor() < 0 ? "kscash.banco.para" : "kscash.banco.de",
                            linha.outro()),
                    x, linhaY, largura, 2, Desenho.TEXTO, true) + 4;
        }
        if (TextosDoBanco.temMensagem(linha.motivo())) {
            linhaY = Desenho.paragrafo(g, fonte, Component.literal("\"" + linha.motivo() + "\""),
                    x, linhaY, largura, 6, Desenho.APAGADO, true) + 4;
        }
        linhaY = Desenho.paragrafo(g, fonte, TextosDoBanco.dia(linha.tick()), x, linhaY, largura,
                1, Desenho.APAGADO, true) + 2;
        Desenho.paragrafo(g, fonte, Component.translatable("kscash.banco.codigo", linha.codigo()),
                x, linhaY, largura, 1, Desenho.APAGADO, true);
    }
}
