package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Os movimentos da conta, com filtro de entradas e saídas. */
final class BancoExtrato extends PaginaDoTelefone {
    private static final String[] FILTROS = {"tudo", "entradas", "saidas"};
    private static final int LISTA = 21;
    private static final int LINHA = 29;

    private int filtro;
    private int rolagem;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.banco.extrato");
    }

    private List<ContaDoBanco.Linha> linhas(Telefone telefone) {
        ContaDoBanco conta = ((TelaDoTelefone) telefone).banco();
        if (conta == null) {
            return List.of();
        }
        return conta.extrato().stream()
                .filter(l -> filtro == 0 || (filtro == 1 ? l.valor() > 0 : l.valor() < 0))
                .toList();
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;

        List<ContaDoBanco.Linha> linhas = linhas(telefone);
        rolagem = Math.max(0, Math.min(rolagem,
                linhas.size() * LINHA - (telefone.altura() - LISTA)));
        g.enableScissor(x, y + LISTA, x + largura, y + telefone.altura());
        if (linhas.isEmpty()) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.banco.sem_movimentos"),
                    x + largura / 2, y + LISTA + 30, Desenho.APAGADO);
        }
        for (int i = 0; i < linhas.size(); i++) {
            ContaDoBanco.Linha linha = linhas.get(i);
            int linhaY = y + LISTA + i * LINHA - rolagem;
            if (linhaY + LINHA < y + LISTA || linhaY > y + telefone.altura()) {
                continue;
            }
            Desenho.cartao(g, x, linhaY, largura, LINHA - 2, Desenho.CARTAO);
            Desenho.linha(g, fonte, TextosDoBanco.resumo(linha).getString(), x + 5, linhaY + 4,
                    largura - 10, Desenho.TEXTO);
            Desenho.texto(g, fonte, TextosDoBanco.dia(linha.tick()), x + 5, linhaY + 15,
                    Desenho.APAGADO);
            String valor = TextosDoBanco.comSinal(linha.valor());
            g.drawString(fonte, valor, x + largura - 5 - fonte.width(valor), linhaY + 15,
                    TextosDoBanco.cor(linha.valor()), false);
        }
        g.disableScissor();
        // O recorte dos apps é um só: depois deste, volta a valer o do telefone.
        g.enableScissor(telefone.esquerda(), y, telefone.esquerda() + telefone.largura(),
                y + telefone.altura());

        for (int i = 0; i < FILTROS.length; i++) {
            Toque.botao(g, fonte, Component.translatable("kscash.banco.filtro." + FILTROS[i]),
                    filtroX(telefone, i), y + 3, 42, 14, mouseX, mouseY,
                    i == filtro ? Desenho.DESTAQUE : Desenho.APAGADO);
        }
    }

    private static int filtroX(Telefone telefone, int indice) {
        return telefone.esquerda() + (telefone.largura() - 3 * 42 - 2 * 3) / 2 + indice * 45;
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        for (int i = 0; i < FILTROS.length; i++) {
            if (Toque.dentro(mouseX, mouseY, filtroX(telefone, i), telefone.topo() + 3, 42, 14)) {
                filtro = i;
                rolagem = 0;
                return true;
            }
        }
        if (mouseY < telefone.topo() + LISTA) {
            return false;
        }
        int indice = (int) (mouseY - telefone.topo() - LISTA + rolagem) / LINHA;
        List<ContaDoBanco.Linha> linhas = linhas(telefone);
        if (indice < linhas.size()) {
            telefone.abrir(new BancoMovimento(linhas.get(indice)));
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
