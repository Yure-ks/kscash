package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.nucleo.Mercado;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** As notícias que mexeram com os preços, da mais nova para a mais antiga. */
final class BolsaNoticias extends PaginaDaBolsa {
    private int rolagem;
    private int alturaDoTexto;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.bolsa.noticias");
    }

    @Override
    void desenhar(GuiGraphics g, TelaDoTelefone tela, Mercado.Painel painel, Font fonte,
                  int mouseX, int mouseY) {
        int x = tela.esquerda() + 4;
        int largura = tela.largura() - 8;
        rolagem = Math.max(0, Math.min(rolagem, alturaDoTexto - tela.altura()));
        int y = tela.topo() + 2 - rolagem;
        if (painel.noticias().isEmpty()) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.sem_noticias"),
                    x + largura / 2, y + 48, Desenho.APAGADO);
        }
        for (Mercado.Noticia n : painel.noticias()) {
            Desenho.texto(g, fonte, TextosDoBanco.dia(n.tick()), x, y,
                    n.alta() ? TextosDaBolsa.ALTA : TextosDaBolsa.BAIXA);
            Component texto = Component.translatable("kscash.bolsa.noticia."
                    + (n.alta() ? "boa." : "ruim.") + n.modelo(), nome(painel, n.empresa()));
            y = Desenho.paragrafo(g, fonte, texto, x, y + 10, largura, 4, Desenho.TEXTO, false)
                    + 6;
        }
        alturaDoTexto = y + rolagem - tela.topo();
    }

    @Override
    public boolean rolar(Telefone telefone, double quanto) {
        rolagem = Math.max(0, rolagem - (int) (quanto * 12));
        return true;
    }
}
