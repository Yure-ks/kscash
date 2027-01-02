package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.Dinheiro;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.nucleo.Mercado;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** As ações que o jogador tem, quanto valem agora e o lucro ou prejuízo de cada uma. */
final class BolsaCarteira extends PaginaDaBolsa {
    private static final int LISTA = 35;
    private static final int LINHA = 33;

    private int rolagem;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.bolsa.carteira");
    }

    private static List<Mercado.Cotacao> minhas(Mercado.Painel painel) {
        return painel.cotacoes().stream().filter(c -> c.posicao().quantidade() > 0).toList();
    }

    @Override
    void desenhar(GuiGraphics g, TelaDoTelefone tela, Mercado.Painel painel, Font fonte,
                  int mouseX, int mouseY) {
        int x = tela.esquerda() + 4;
        int y = tela.topo();
        int largura = tela.largura() - 8;
        int meio = x + largura / 2;
        List<Mercado.Cotacao> minhas = minhas(painel);
        long investido = minhas.stream()
                .mapToLong(c -> c.posicao().custo() + c.posicao().taxas()).sum();
        long lucro = minhas.stream()
                .mapToLong(c -> TextosDaBolsa.lucro(c, painel.corretagem())).sum();

        Desenho.cartao(g, x, y + 1, largura, 31, Desenho.CARTAO);
        Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.voce_investiu",
                Dinheiro.formatar(investido)), meio, y + 6, Desenho.TEXTO);
        Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.resultado",
                TextosDaBolsa.comSinal(lucro)), meio, y + 19, TextosDaBolsa.cor(lucro));

        rolagem = Math.max(0, Math.min(rolagem,
                minhas.size() * LINHA - (tela.altura() - LISTA)));
        if (minhas.isEmpty()) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.carteira_vazia"),
                    meio, y + LISTA + 30, Desenho.APAGADO);
        }
        g.enableScissor(x, y + LISTA, x + largura, y + tela.altura());
        for (int i = 0; i < minhas.size(); i++) {
            Mercado.Cotacao c = minhas.get(i);
            int linhaY = y + LISTA + i * LINHA - rolagem;
            Desenho.cartao(g, x, linhaY, largura, LINHA - 2, Desenho.CARTAO);
            Desenho.linha(g, fonte, c.nome(), x + 4, linhaY + 2, largura - 8, Desenho.TEXTO);
            Desenho.texto(g, fonte, TextosDaBolsa.acoes(c.posicao().quantidade()), x + 4,
                    linhaY + 12, Desenho.APAGADO);
            String vale = Dinheiro.formatar(TextosDaBolsa.valorDeVenda(c,
                    c.posicao().quantidade(), painel.corretagem()));
            g.drawString(fonte, vale, x + largura - 4 - fonte.width(vale), linhaY + 12,
                    Desenho.TEXTO, false);
            long ganho = TextosDaBolsa.lucro(c, painel.corretagem());
            String texto = TextosDaBolsa.comSinal(ganho);
            g.drawString(fonte, texto, x + largura - 4 - fonte.width(texto), linhaY + 22,
                    TextosDaBolsa.cor(ganho), false);
        }
        g.disableScissor();
    }

    @Override
    boolean clicar(TelaDoTelefone tela, Mercado.Painel painel, double mouseX, double mouseY) {
        if (mouseY < tela.topo() + LISTA) {
            return false;
        }
        int indice = (int) (mouseY - tela.topo() - LISTA + rolagem) / LINHA;
        List<Mercado.Cotacao> minhas = minhas(painel);
        if (indice < minhas.size()) {
            tela.abrir(new BolsaEmpresa(minhas.get(indice).id()));
            return true;
        }
        return false;
    }

    @Override
    public boolean rolar(Telefone telefone, double quanto) {
        rolagem = Math.max(0, rolagem - (int) (quanto * 15));
        return true;
    }
}
