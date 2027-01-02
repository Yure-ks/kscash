package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.Dinheiro;
import io.github.yure_ks.kscash.nucleo.Mercado;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Uma empresa: preço, um gráfico pequeno, o que o jogador tem e os botões de negociar. */
final class BolsaEmpresa extends PaginaDaBolsa {
    private static final int GRAFICO = 38;
    private static final int ALTURA_DO_GRAFICO = 52;
    private static final int BOTOES = 150;

    private final String id;

    BolsaEmpresa(String id) {
        this.id = id;
    }

    @Override
    public Component titulo() {
        return Component.literal(id);
    }

    @Override
    void desenhar(GuiGraphics g, TelaDoTelefone tela, Mercado.Painel painel, Font fonte,
                  int mouseX, int mouseY) {
        int x = tela.esquerda() + 4;
        int y = tela.topo();
        int largura = tela.largura() - 8;
        int meio = x + largura / 2;
        Mercado.Cotacao c = cotacao(painel, id);
        if (c == null) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.fora"), meio, y + 50,
                    Desenho.APAGADO);
            return;
        }
        Desenho.centrado(g, fonte, Component.literal(c.nome()), meio, y + 1, Desenho.TEXTO);
        Desenho.grande(g, fonte, Component.literal(Dinheiro.formatar(c.preco())), meio, y + 12,
                largura, Desenho.TEXTO);
        Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.no_dia",
                TextosDaBolsa.variacao(c.variacao())), meio, y + 27,
                TextosDaBolsa.cor(c.variacao()));

        Desenho.cartao(g, x, y + GRAFICO, largura, ALTURA_DO_GRAFICO, Desenho.CARTAO);
        Grafico.desenhar(g, c.historico(), x + 4, y + GRAFICO + 4, largura - 8,
                ALTURA_DO_GRAFICO - 8);
        Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.toque_grafico"), meio,
                y + GRAFICO + ALTURA_DO_GRAFICO + 2, Desenho.APAGADO);

        Mercado.Posicao posicao = c.posicao();
        int base = y + 105;
        Desenho.linha(g, fonte, Component.translatable("kscash.bolsa.setor_risco", c.setor(),
                TextosDaBolsa.risco(c)).getString(), x, base, largura, Desenho.APAGADO);
        if (posicao.quantidade() == 0) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.sem_posicao"), meio,
                    base + 18, Desenho.APAGADO);
        } else {
            long lucro = TextosDaBolsa.lucro(c, painel.corretagem());
            Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.voce_tem",
                    TextosDaBolsa.acoes(posicao.quantidade())), meio, base + 13, Desenho.TEXTO);
            Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.resultado",
                    TextosDaBolsa.comSinal(lucro)), meio, base + 24, TextosDaBolsa.cor(lucro));
        }
        int metade = (largura - 4) / 2;
        if (painel.pausada()) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.pausada"), meio,
                    y + BOTOES + 7, TextosDaBolsa.BAIXA);
            return;
        }
        if (c.negociavel()) {
            Toque.principal(g, fonte, Component.translatable("kscash.bolsa.comprar"), x,
                    y + BOTOES, metade, 22, mouseX, mouseY);
        }
        if (posicao.quantidade() > 0) {
            Toque.botao(g, fonte, Component.translatable("kscash.bolsa.vender"), x + metade + 4,
                    y + BOTOES, metade, 22, mouseX, mouseY, Desenho.TEXTO);
        }
    }

    @Override
    boolean clicar(TelaDoTelefone tela, Mercado.Painel painel, double mouseX, double mouseY) {
        Mercado.Cotacao c = cotacao(painel, id);
        if (c == null) {
            return false;
        }
        int x = tela.esquerda() + 4;
        int y = tela.topo();
        int largura = tela.largura() - 8;
        int metade = (largura - 4) / 2;
        if (Toque.dentro(mouseX, mouseY, x, y + GRAFICO, largura, ALTURA_DO_GRAFICO)) {
            tela.abrir(new BolsaGrafico(id));
            return true;
        }
        if (painel.pausada()) {
            return false;
        }
        if (c.negociavel() && Toque.dentro(mouseX, mouseY, x, y + BOTOES, metade, 22)) {
            tela.abrir(new BolsaQuantidade(id, true));
            return true;
        }
        if (c.posicao().quantidade() > 0
                && Toque.dentro(mouseX, mouseY, x + metade + 4, y + BOTOES, metade, 22)) {
            tela.abrir(new BolsaQuantidade(id, false));
            return true;
        }
        return false;
    }
}
