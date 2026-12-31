package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Os valores mais comuns de saque, ou digitar outro. */
final class CaixaSaque extends PaginaDoTelefone {
    private static final int[] VALORES = {20, 50, 100, 200, 500, 1_000};
    private static final int GRADE = 30;
    private static final int OUTRO = 92;

    private String erro;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.caixa.sacar");
    }

    /** A chave do motivo para não sacar este valor, ou null se dá. */
    static String impedimento(ContaDoBanco conta, long centavos) {
        if (conta == null) {
            return "kscash.banco.carregando";
        }
        if (centavos <= 0) {
            return "kscash.banco.erro.sem_valor";
        }
        if (centavos > conta.saldo()) {
            return "kscash.resultado.saldo_insuficiente";
        }
        return centavos > conta.disponivelParaSaque() ? "kscash.caixa.erro.limite_do_dia" : null;
    }

    /** O saldo e quanto ainda pode sair hoje, no alto das telas de saque. */
    static void cabecalho(GuiGraphics g, Font fonte, ContaDoBanco conta, int meio, int y) {
        if (conta == null) {
            return;
        }
        Desenho.centrado(g, fonte, Component.translatable("kscash.banco.saldo_de",
                TextosDoBanco.dinheiro(conta.saldo())), meio, y, Desenho.TEXTO);
        Desenho.centrado(g, fonte, Component.translatable("kscash.caixa.disponivel",
                TextosDoBanco.dinheiro(conta.disponivelParaSaque())), meio, y + 11,
                Desenho.APAGADO);
    }

    private static int botaoX(Telefone telefone, int indice) {
        return telefone.esquerda() + 4 + indice % 3 * 44;
    }

    private static int botaoY(Telefone telefone, int indice) {
        return telefone.topo() + GRADE + indice / 3 * 29;
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;

        cabecalho(g, fonte, ((TelaDoTelefone) telefone).banco(), x + largura / 2, y + 4);
        for (int i = 0; i < VALORES.length; i++) {
            Toque.botao(g, fonte, Component.literal("K$ " + VALORES[i]), botaoX(telefone, i),
                    botaoY(telefone, i), 42, 25, mouseX, mouseY, Desenho.TEXTO);
        }
        Toque.botao(g, fonte, Component.translatable("kscash.caixa.outro_valor"), x, y + OUTRO,
                largura, 22, mouseX, mouseY, Desenho.TEXTO);
        if (erro != null) {
            Desenho.paragrafo(g, fonte, Component.translatable(erro), x, y + OUTRO + 30, largura,
                    3, Desenho.ERRO, true);
        }
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        ContaDoBanco conta = ((TelaDoTelefone) telefone).banco();
        for (int i = 0; i < VALORES.length; i++) {
            if (Toque.dentro(mouseX, mouseY, botaoX(telefone, i), botaoY(telefone, i), 42, 25)) {
                long centavos = VALORES[i] * 100L;
                erro = impedimento(conta, centavos);
                if (erro == null) {
                    telefone.abrir(new CaixaConfirmarSaque(centavos));
                }
                return true;
            }
        }
        if (Toque.dentro(mouseX, mouseY, telefone.esquerda() + 4, telefone.topo() + OUTRO,
                telefone.largura() - 8, 22)) {
            telefone.abrir(new CaixaOutroValor());
            return true;
        }
        return false;
    }
}
