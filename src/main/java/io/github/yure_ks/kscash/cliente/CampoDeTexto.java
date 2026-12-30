package io.github.yure_ks.kscash.cliente;

import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Um campo onde se escreve pelo teclado. */
final class CampoDeTexto {
    private final int maximo;
    private String texto = "";

    CampoDeTexto(int maximo) {
        this.maximo = maximo;
    }

    String texto() {
        return texto;
    }

    boolean digitar(char caractere) {
        if (!SharedConstants.isAllowedChatCharacter(caractere)) {
            return false;
        }
        if (texto.length() < maximo) {
            texto += caractere;
        }
        return true;
    }

    boolean apertar(int tecla) {
        if (tecla != GLFW.GLFW_KEY_BACKSPACE) {
            return false;
        }
        if (!texto.isEmpty()) {
            texto = texto.substring(0, texto.length() - 1);
        }
        return true;
    }

    /** A altura do campo é de {@code linhas} linhas de texto, mais as bordas. */
    void desenhar(GuiGraphics g, Font fonte, int x, int y, int largura, int linhas,
                  Component dica) {
        int altura = linhas * Desenho.ALTURA_DA_LINHA + 6;
        Desenho.cartao(g, x, y, largura, altura, Desenho.CARTAO_CLARO);
        String cursor = Util.getMillis() / 500 % 2 == 0 ? "_" : "";
        if (texto.isEmpty()) {
            Desenho.linha(g, fonte, dica.getString(), x + 5, y + 4, largura - 10,
                    Desenho.APAGADO);
            return;
        }
        List<FormattedText> partes = fonte.getSplitter()
                .splitLines(texto + cursor, largura - 10, net.minecraft.network.chat.Style.EMPTY);
        int primeira = Math.max(0, partes.size() - linhas);
        for (int i = primeira; i < partes.size(); i++) {
            g.drawString(fonte, partes.get(i).getString(), x + 5,
                    y + 4 + (i - primeira) * Desenho.ALTURA_DA_LINHA, Desenho.TEXTO, false);
        }
    }
}
