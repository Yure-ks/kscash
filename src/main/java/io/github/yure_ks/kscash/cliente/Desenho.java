package io.github.yure_ks.kscash.cliente;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Cores e formas do visual escuro do telefone. */
final class Desenho {
    static final int APARELHO = 0xFF000000;
    static final int TELA = 0xFF1C1C20;
    static final int CARTAO = 0xFF2E2E34;
    static final int CARTAO_CLARO = 0xFF3C3C44;
    static final int TEXTO = 0xFFF2F2F2;
    static final int APAGADO = 0xFFB3B3B3;
    static final int DESTAQUE = 0xFF5DCAA5;
    static final int ERRO = 0xFFF09595;

    static final int ALTURA_DA_LINHA = 10;

    /** Retângulo com os cantos arredondados. */
    static void cartao(GuiGraphics g, int x, int y, int largura, int altura, int cor) {
        g.fill(x + 2, y, x + largura - 2, y + 1, cor);
        g.fill(x + 1, y + 1, x + largura - 1, y + 2, cor);
        g.fill(x, y + 2, x + largura, y + altura - 2, cor);
        g.fill(x + 1, y + altura - 2, x + largura - 1, y + altura - 1, cor);
        g.fill(x + 2, y + altura - 1, x + largura - 2, y + altura, cor);
    }

    static void texto(GuiGraphics g, Font fonte, Component texto, int x, int y, int cor) {
        g.drawString(fonte, texto, x, y, cor, false);
    }

    static void centrado(GuiGraphics g, Font fonte, Component texto, int meio, int y, int cor) {
        g.drawString(fonte, texto, meio - fonte.width(texto) / 2, y, cor, false);
    }

    /** Texto centrado e maior, para valores; diminui se não couber na largura. */
    static void grande(GuiGraphics g, Font fonte, Component texto, int meio, int y, int largura,
                       int cor) {
        float escala = Math.min(1.5F, (float) largura / Math.max(1, fonte.width(texto)));
        g.pose().pushPose();
        g.pose().translate(meio, y, 0);
        g.pose().scale(escala, escala, 1);
        g.drawString(fonte, texto, -fonte.width(texto) / 2, 0, cor, false);
        g.pose().popPose();
    }

    /** Uma linha só, cortada com reticências se não couber. */
    static void linha(GuiGraphics g, Font fonte, String texto, int x, int y, int largura,
                      int cor) {
        String cabe = fonte.width(texto) <= largura ? texto
                : fonte.plainSubstrByWidth(texto, largura - fonte.width("...")) + "...";
        g.drawString(fonte, cabe, x, y, cor, false);
    }

    /** Escreve em várias linhas, até o limite, e devolve o y depois da última. */
    static int paragrafo(GuiGraphics g, Font fonte, Component texto, int x, int y, int largura,
                         int maximoDeLinhas, int cor, boolean centralizado) {
        List<FormattedCharSequence> linhas = fonte.split(texto, largura);
        for (int i = 0; i < linhas.size() && i < maximoDeLinhas; i++) {
            FormattedCharSequence linha = linhas.get(i);
            int inicio = centralizado ? x + (largura - fonte.width(linha)) / 2 : x;
            g.drawString(fonte, linha, inicio, y, cor, false);
            y += ALTURA_DA_LINHA;
        }
        return y;
    }

    private Desenho() {
    }
}
