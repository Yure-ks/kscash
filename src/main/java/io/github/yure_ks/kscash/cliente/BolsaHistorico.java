package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.Dinheiro;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.nucleo.Mercado;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** As últimas compras e vendas. Nas vendas, o lucro ou prejuízo com as taxas. */
final class BolsaHistorico extends PaginaDaBolsa {
    private static final int LINHA = 33;

    private int rolagem;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.bolsa.historico");
    }

    @Override
    void desenhar(GuiGraphics g, TelaDoTelefone tela, Mercado.Painel painel, Font fonte,
                  int mouseX, int mouseY) {
        int x = tela.esquerda() + 4;
        int y = tela.topo();
        int largura = tela.largura() - 8;
        rolagem = Math.max(0, Math.min(rolagem,
                painel.negocios().size() * LINHA - tela.altura()));
        if (painel.negocios().isEmpty()) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.sem_negocios"),
                    x + largura / 2, y + 50, Desenho.APAGADO);
        }
        for (int i = 0; i < painel.negocios().size(); i++) {
            Mercado.Negocio n = painel.negocios().get(i);
            int linhaY = y + 1 + i * LINHA - rolagem;
            if (linhaY + LINHA < y || linhaY > y + tela.altura()) {
                continue;
            }
            Desenho.cartao(g, x, linhaY, largura, LINHA - 2, Desenho.CARTAO);
            Desenho.linha(g, fonte, Component.translatable(
                    n.compra() ? "kscash.bolsa.compra_de" : "kscash.bolsa.venda_de",
                    n.quantidade(), n.empresa()).getString(), x + 4, linhaY + 2, largura - 8,
                    Desenho.TEXTO);
            Desenho.texto(g, fonte, TextosDoBanco.dia(n.tick()), x + 4, linhaY + 12,
                    Desenho.APAGADO);
            String total = n.compra() ? Dinheiro.formatar(-n.valor() - n.taxa())
                    : TextosDaBolsa.comSinal(n.valor() - n.taxa());
            g.drawString(fonte, total, x + largura - 4 - fonte.width(total), linhaY + 12,
                    Desenho.TEXTO, false);
            if (!n.compra()) {
                Desenho.texto(g, fonte, Component.translatable("kscash.bolsa.resultado",
                        TextosDaBolsa.comSinal(n.lucro())), x + 4, linhaY + 22,
                        TextosDaBolsa.cor(n.lucro()));
            }
        }
    }

    @Override
    public boolean rolar(Telefone telefone, double quanto) {
        rolagem = Math.max(0, rolagem - (int) (quanto * 15));
        return true;
    }
}
