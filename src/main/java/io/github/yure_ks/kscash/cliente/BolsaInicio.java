package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.Dinheiro;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.nucleo.Mercado;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** A lista de empresas, com o resumo do que o jogador tem investido. */
final class BolsaInicio extends PaginaDaBolsa {
    private static final int ATALHOS = 35;
    private static final int LISTA = 53;
    private static final int LINHA = 23;
    private static final String[] NOMES = {"carteira", "historico", "noticias"};

    private int rolagem;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.app.ksbolsa");
    }

    private static int atalhoX(Telefone telefone, int indice) {
        return telefone.esquerda() + 1 + indice * 46;
    }

    @Override
    void desenhar(GuiGraphics g, TelaDoTelefone tela, Mercado.Painel painel, Font fonte,
                  int mouseX, int mouseY) {
        int x = tela.esquerda() + 4;
        int y = tela.topo();
        int largura = tela.largura() - 8;
        int meio = x + largura / 2;

        long vale = 0;
        long lucro = 0;
        for (Mercado.Cotacao c : painel.cotacoes()) {
            if (c.posicao().quantidade() > 0) {
                vale += TextosDaBolsa.valorDeVenda(c, c.posicao().quantidade(),
                        painel.corretagem());
                lucro += TextosDaBolsa.lucro(c, painel.corretagem());
            }
        }
        Desenho.cartao(g, x, y + 1, largura, 31, Desenho.CARTAO);
        if (painel.pausada()) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.pausada"), meio,
                    y + 13, TextosDaBolsa.BAIXA);
        } else {
            Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.suas_acoes_valem",
                    Dinheiro.formatar(vale)), meio, y + 6, Desenho.TEXTO);
            Desenho.centrado(g, fonte, Component.translatable("kscash.bolsa.resultado",
                    TextosDaBolsa.comSinal(lucro)), meio, y + 19, TextosDaBolsa.cor(lucro));
        }
        for (int i = 0; i < NOMES.length; i++) {
            Toque.botao(g, fonte, Component.translatable("kscash.bolsa." + NOMES[i]),
                    atalhoX(tela, i), y + ATALHOS, 44, 15, mouseX, mouseY, Desenho.TEXTO);
        }

        rolagem = Math.max(0, Math.min(rolagem,
                painel.cotacoes().size() * LINHA - (tela.altura() - LISTA)));
        g.enableScissor(x, y + LISTA, x + largura, y + tela.altura());
        for (int i = 0; i < painel.cotacoes().size(); i++) {
            Mercado.Cotacao c = painel.cotacoes().get(i);
            int linhaY = y + LISTA + i * LINHA - rolagem;
            Desenho.cartao(g, x, linhaY, largura, LINHA - 2,
                    Toque.dentro(mouseX, mouseY, x, Math.max(linhaY, y + LISTA), largura,
                            LINHA - 2) ? Desenho.CARTAO_CLARO : Desenho.CARTAO);
            String preco = Dinheiro.formatar(c.preco());
            // Em cima, o nome e quantas o jogador tem; embaixo, código, preço e variação.
            String minhas = c.posicao().quantidade() > 0 ? "×" + c.posicao().quantidade() : "";
            g.drawString(fonte, minhas, x + largura - 4 - fonte.width(minhas), linhaY + 2,
                    Desenho.DESTAQUE, false);
            Desenho.linha(g, fonte, c.nome(), x + 4, linhaY + 2,
                    largura - 12 - fonte.width(minhas), Desenho.TEXTO);
            g.drawString(fonte, c.id(), x + 4, linhaY + 12, Desenho.APAGADO, false);
            String variacao = TextosDaBolsa.variacao(c.variacao());
            g.drawString(fonte, variacao, x + largura - 4 - fonte.width(variacao), linhaY + 12,
                    TextosDaBolsa.cor(c.variacao()), false);
            g.drawString(fonte, preco, x + largura - 48 - fonte.width(preco), linhaY + 12,
                    Desenho.TEXTO, false);
        }
        g.disableScissor();
    }

    @Override
    boolean clicar(TelaDoTelefone tela, Mercado.Painel painel, double mouseX, double mouseY) {
        for (int i = 0; i < NOMES.length; i++) {
            if (Toque.dentro(mouseX, mouseY, atalhoX(tela, i), tela.topo() + ATALHOS, 44, 15)) {
                tela.abrir(switch (i) {
                    case 0 -> new BolsaCarteira();
                    case 1 -> new BolsaHistorico();
                    default -> new BolsaNoticias();
                });
                return true;
            }
        }
        if (mouseY < tela.topo() + LISTA) {
            return false;
        }
        int indice = (int) (mouseY - tela.topo() - LISTA + rolagem) / LINHA;
        if (indice < painel.cotacoes().size()) {
            tela.abrir(new BolsaEmpresa(painel.cotacoes().get(indice).id()));
            return true;
        }
        return false;
    }

    @Override
    public boolean rolar(Telefone telefone, double quanto) {
        rolagem = Math.max(0, rolagem - (int) (quanto * 12));
        return true;
    }
}
