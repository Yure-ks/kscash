package io.github.yure_ks.kscash.api.cliente;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;

/** Uma tela dentro do telefone. Desenhe só dentro da área dada por {@link Telefone}. */
public abstract class PaginaDoTelefone {
    /** O título no alto da tela, ou null para usar a área toda. */
    @Nullable
    public Component titulo() {
        return null;
    }

    /** Chamado uma vez, quando a tela aparece pela primeira vez. */
    public void aoAbrir(Telefone telefone) {
    }

    public abstract void desenhar(GuiGraphics desenho, Telefone telefone, int mouseX, int mouseY);

    /** @return true se o clique foi usado */
    public boolean clicar(Telefone telefone, double x, double y) {
        return false;
    }

    /** Devolva true numa tela com campo de texto, para as teclas não fecharem o telefone. */
    /** Se o aparelho vira de lado nesta tela, para ter mais largura (gráficos). */
    public boolean deitado() {
        return false;
    }

    public boolean usaTeclado() {
        return false;
    }

    public boolean apertar(Telefone telefone, int tecla) {
        return false;
    }

    public boolean digitar(Telefone telefone, char caractere) {
        return false;
    }

    public boolean rolar(Telefone telefone, double quanto) {
        return false;
    }
}
