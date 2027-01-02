package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.Dinheiro;
import io.github.yure_ks.kscash.nucleo.Mercado;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** O gráfico grande, com o telefone deitado. */
final class BolsaGrafico extends PaginaDaBolsa {
    /** Dias de Minecraft de cada período; o último mostra tudo o que está guardado. */
    private static final int[] DIAS = {1, 5, 0};
    private static final String[] NOMES = {"um_dia", "cinco_dias", "tudo"};

    private final String id;
    private int periodo = 1;

    BolsaGrafico(String id) {
        this.id = id;
    }

    @Override
    public boolean deitado() {
        return true;
    }

    private static int botaoX(TelaDoTelefone tela, int indice) {
        return tela.esquerda() + (tela.largura() - 3 * 50 - 2 * 4) / 2 + indice * 54;
    }

    private static int botaoY(TelaDoTelefone tela) {
        return tela.topo() + tela.altura() - 15;
    }

    @Override
    void desenhar(GuiGraphics g, TelaDoTelefone tela, Mercado.Painel painel, Font fonte,
                  int mouseX, int mouseY) {
        int x = tela.esquerda() + 4;
        int y = tela.topo();
        int largura = tela.largura() - 8;
        Mercado.Cotacao c = cotacao(painel, id);
        if (c == null) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.fora"),
                    x + largura / 2, y + 40, Desenho.APAGADO);
            return;
        }
        List<Long> todos = c.historico();
        int pontos = DIAS[periodo] == 0 ? todos.size()
                : DIAS[periodo] * Mercado.pontosPorDia(painel.segundos()) + 1;
        List<Long> precos = todos.subList(Math.max(0, todos.size() - pontos), todos.size());
        int area = y + 13;
        int altura = tela.altura() - 13 - 30;
        Desenho.cartao(g, x, area, largura, altura, Desenho.CARTAO);
        if (precos.size() >= 2) {
            long menor = precos.stream().mapToLong(Long::longValue).min().orElse(0);
            long maior = precos.stream().mapToLong(Long::longValue).max().orElse(0);
            Grafico.desenhar(g, precos, x + 4, area + 4, largura - 8, altura - 8);

            Desenho.texto(g, fonte, Component.translatable("kscash.bolsa.menor",
                    Dinheiro.formatar(menor)), x, area + altura + 2, Desenho.APAGADO);
            Component alto = Component.translatable("kscash.bolsa.maior",
                    Dinheiro.formatar(maior));
            Desenho.texto(g, fonte, alto, x + largura - fonte.width(alto), area + altura + 2,
                    Desenho.APAGADO);

            // Com o mouse sobre o gráfico, o cabeçalho mostra o preço daquele ponto.
            if (Toque.dentro(mouseX, mouseY, x + 4, area, largura - 8, altura)) {
                int i = (int) Math.round((mouseX - x - 4) * (precos.size() - 1.0)
                        / (largura - 9));
                i = Math.max(0, Math.min(precos.size() - 1, i));
                int colunaX = x + 4 + (int) Math.round(i * (largura - 9.0) / (precos.size() - 1));
                g.fill(colunaX, area + 2, colunaX + 1, area + altura - 2, 0x60FFFFFF);
                Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.ponto",
                                Dinheiro.formatar(precos.get(i)),
                                (long) (precos.size() - 1 - i) * painel.segundos() / 60),
                        x + largura / 2, y + 2, Desenho.TEXTO);
            } else {
                int variacao = (int) Math.round((precos.get(precos.size() - 1) - precos.get(0))
                        * 10_000.0 / precos.get(0));
                String cabecalho = c.nome() + "  " + Dinheiro.formatar(c.preco()) + "  ";
                String quanto = TextosDaBolsa.variacao(variacao);
                int inicio = x + (largura - fonte.width(cabecalho + quanto)) / 2;
                g.drawString(fonte, cabecalho, inicio, y + 2, Desenho.TEXTO, false);
                g.drawString(fonte, quanto, inicio + fonte.width(cabecalho), y + 2,
                        TextosDaBolsa.cor(variacao), false);
            }
        }
        for (int i = 0; i < NOMES.length; i++) {
            Toque.botao(g, fonte, Component.translatable("kscash.bolsa.periodo." + NOMES[i]),
                    botaoX(tela, i), botaoY(tela), 50, 14, mouseX, mouseY,
                    i == periodo ? Desenho.DESTAQUE : Desenho.APAGADO);
        }
    }

    @Override
    boolean clicar(TelaDoTelefone tela, Mercado.Painel painel, double mouseX, double mouseY) {
        for (int i = 0; i < NOMES.length; i++) {
            if (Toque.dentro(mouseX, mouseY, botaoX(tela, i), botaoY(tela), 50, 14)) {
                periodo = i;
                return true;
            }
        }
        return false;
    }
}
