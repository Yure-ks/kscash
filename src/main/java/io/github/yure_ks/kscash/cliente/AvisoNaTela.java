package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;

/** O aviso que aparece no canto da tela, com ou sem o telefone na mão. */
final class AvisoNaTela implements Toast {
    private static final long DURACAO = 6000;

    private final CaixaDeAvisos.Aviso aviso;

    AvisoNaTela(CaixaDeAvisos.Aviso aviso) {
        this.aviso = aviso;
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent avisos, long tempo) {
        Font fonte = Minecraft.getInstance().font;
        Desenho.cartao(g, 0, 0, width(), height(), Desenho.CARTAO);
        g.fill(0, 2, 3, height() - 2, Desenho.DESTAQUE);
        Desenho.texto(g, fonte, TextoDosAvisos.app(aviso), 8, 3, Desenho.DESTAQUE);
        Desenho.paragrafo(g, fonte, TextoDosAvisos.texto(aviso), 8, 13, width() - 12, 2,
                Desenho.TEXTO, false);
        return tempo >= DURACAO ? Visibility.HIDE : Visibility.SHOW;
    }
}
