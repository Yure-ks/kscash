package io.github.yure_ks.kscash.cliente;

import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** O gráfico de linha dos preços, desenhado coluna por coluna. */
final class Grafico {

    /** Verde se terminou acima de onde começou, vermelho se abaixo. */
    static void desenhar(GuiGraphics g, List<Long> precos, int x, int y, int largura,
                         int altura) {
        if (precos.size() < 2) {
            return;
        }
        long menor = precos.stream().mapToLong(Long::longValue).min().orElse(0);
        long maior = precos.stream().mapToLong(Long::longValue).max().orElse(0);
        int cor = precos.get(precos.size() - 1) >= precos.get(0)
                ? TextosDaBolsa.ALTA : TextosDaBolsa.BAIXA;
        int anterior = -1;
        for (int coluna = 0; coluna < largura; coluna++) {
            double posicao = coluna * (precos.size() - 1.0) / (largura - 1);
            int i = (int) posicao;
            double fim = precos.get(Math.min(i + 1, precos.size() - 1));
            double preco = precos.get(i) + (fim - precos.get(i)) * (posicao - i);
            int ponto = altura(preco, menor, maior, y, altura);
            int de = anterior < 0 ? ponto : anterior;
            // Liga ao ponto da coluna anterior, para a linha não ficar furada.
            g.fill(x + coluna, Math.min(de, ponto), x + coluna + 1, Math.max(de, ponto) + 1, cor);
            anterior = ponto;
        }
    }

    static int altura(double preco, long menor, long maior, int y, int altura) {
        if (maior == menor) {
            return y + altura / 2;
        }
        return y + (int) Math.round((maior - preco) * (altura - 1) / (maior - menor));
    }

    private Grafico() {
    }
}
