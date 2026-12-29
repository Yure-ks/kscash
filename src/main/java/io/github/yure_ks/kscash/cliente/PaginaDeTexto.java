package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.function.Function;

/** Um título, um destaque e um texto. Usada pelos apps que ainda vão chegar. */
final class PaginaDeTexto extends PaginaDoTelefone {
    private final Component titulo;
    private final Function<Telefone, Component> destaque;
    private final Component texto;

    PaginaDeTexto(Component titulo, Function<Telefone, Component> destaque, Component texto) {
        this.titulo = titulo;
        this.destaque = destaque;
        this.texto = texto;
    }

    @Override
    public Component titulo() {
        return titulo;
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        int x = telefone.esquerda() + 8;
        int largura = telefone.largura() - 16;
        int y = Desenho.paragrafo(g, fonte, destaque.apply(telefone), x, telefone.topo() + 40,
                largura, 3, Desenho.TEXTO, true);
        Desenho.paragrafo(g, fonte, texto, x, y + 8, largura, 6, Desenho.APAGADO, true);
    }
}
