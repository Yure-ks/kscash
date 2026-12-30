package io.github.yure_ks.kscash.cliente;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Botões e teclados desenhados dentro do telefone, e onde o mouse está sobre eles. */
final class Toque {
    static final String[] TECLADO_DE_SENHA =
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "←", "0", "OK"};
    static final String[] TECLADO_DE_VALOR =
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "00", "0", "←"};
    private static final int LARGURA_DA_TECLA = 36;
    private static final int VAO = 3;

    static boolean dentro(double mouseX, double mouseY, int x, int y, int largura, int altura) {
        return mouseX >= x && mouseX < x + largura && mouseY >= y && mouseY < y + altura;
    }

    static void botao(GuiGraphics g, Font fonte, Component texto, int x, int y, int largura,
                      int altura, int mouseX, int mouseY, int corDoTexto) {
        boolean sobre = dentro(mouseX, mouseY, x, y, largura, altura);
        Desenho.cartao(g, x, y, largura, altura, sobre ? Desenho.CARTAO_CLARO : Desenho.CARTAO);
        Desenho.centrado(g, fonte, texto, x + largura / 2, y + (altura - 8) / 2, corDoTexto);
    }

    /** O botão da ação principal da tela, em verde. */
    static void principal(GuiGraphics g, Font fonte, Component texto, int x, int y, int largura,
                          int altura, int mouseX, int mouseY) {
        boolean sobre = dentro(mouseX, mouseY, x, y, largura, altura);
        Desenho.cartao(g, x, y, largura, altura, sobre ? 0xFF7FDDBC : Desenho.DESTAQUE);
        Desenho.centrado(g, fonte, texto, x + largura / 2, y + (altura - 8) / 2, 0xFF0B2A20);
    }

    /** Teclado de 3 colunas, centrado, a partir da altura {@code y}. */
    static void teclado(GuiGraphics g, Font fonte, String[] teclas, int meio, int y,
                        int alturaDaTecla, int mouseX, int mouseY) {
        for (int i = 0; i < teclas.length; i++) {
            botao(g, fonte, Component.literal(teclas[i]), teclaX(meio, i),
                    teclaY(y, alturaDaTecla, i), LARGURA_DA_TECLA, alturaDaTecla, mouseX, mouseY,
                    teclas[i].equals("OK") ? Desenho.DESTAQUE : Desenho.TEXTO);
        }
    }

    /** A tecla sob o mouse, ou null. */
    static String tecla(String[] teclas, int meio, int y, int alturaDaTecla, double mouseX,
                        double mouseY) {
        for (int i = 0; i < teclas.length; i++) {
            if (dentro(mouseX, mouseY, teclaX(meio, i), teclaY(y, alturaDaTecla, i),
                    LARGURA_DA_TECLA, alturaDaTecla)) {
                return teclas[i];
            }
        }
        return null;
    }

    private static int teclaX(int meio, int indice) {
        return meio - (3 * LARGURA_DA_TECLA + 2 * VAO) / 2 + indice % 3 * (LARGURA_DA_TECLA + VAO);
    }

    private static int teclaY(int y, int altura, int indice) {
        return y + indice / 3 * (altura + VAO);
    }

    /** Seis posições de senha; as preenchidas ficam verdes, sem mostrar os números. */
    static void pontos(GuiGraphics g, int meio, int y, int preenchidos) {
        int x = meio - (6 * 8 + 5 * 5) / 2;
        for (int i = 0; i < 6; i++) {
            Desenho.cartao(g, x + i * 13, y, 8, 8,
                    i < preenchidos ? Desenho.DESTAQUE : Desenho.CARTAO_CLARO);
        }
    }

    private Toque() {
    }
}
