package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.AppDoTelefone;
import io.github.yure_ks.kscash.api.cliente.AppsDoTelefone;
import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.EstadoDoTelefone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Avisos no alto e os apps embaixo. */
final class PaginaInicial extends PaginaDoTelefone {
    private static final int CARTAO = 50;
    private static final int COLUNA = 44;
    private static final int LINHA = 46;
    private static final int ICONE = 28;
    private static final int COLUNAS = 3;
    private static final int LINHAS_VISIVEIS = 3;

    private int primeiraLinha;

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        TelaDoTelefone tela = (TelaDoTelefone) telefone;
        Font fonte = Minecraft.getInstance().font;
        EstadoDoTelefone estado = tela.estado();
        int x = telefone.esquerda() + 4;
        int y = telefone.topo() + 3;
        int largura = telefone.largura() - 8;

        Desenho.cartao(g, x, y, largura, CARTAO, Desenho.CARTAO);
        if (estado.ehDono()) {
            Desenho.texto(g, fonte, estado.naoLidos() > 0
                    ? Component.translatable("kscash.tela.avisos_novos", estado.naoLidos())
                    : Component.translatable("kscash.tela.avisos"), x + 5, y + 4,
                    Desenho.DESTAQUE);
            Component ultimo = estado.avisos().isEmpty()
                    ? Component.translatable("kscash.tela.sem_avisos")
                    : TextoDosAvisos.texto(estado.avisos().get(0));
            Desenho.paragrafo(g, fonte, ultimo, x + 5, y + 16, largura - 10, 3,
                    Desenho.TEXTO, false);
            // Reticências no alto do cartão quando o aviso não coube inteiro.
            if (fonte.split(ultimo, largura - 10).size() > 3) {
                Desenho.texto(g, fonte, Component.literal("..."), x + largura - 12, y + 4,
                        Desenho.APAGADO);
            }
        } else {
            Desenho.paragrafo(g, fonte,
                    Component.translatable("kscash.tela.de_outra_pessoa", estado.nome()),
                    x + 5, y + 13, largura - 10, 2, Desenho.TEXTO, true);
        }

        List<AppDoTelefone> apps = AppsDoTelefone.todos();
        for (int i = primeiraLinha * COLUNAS;
             i < apps.size() && i < (primeiraLinha + LINHAS_VISIVEIS) * COLUNAS; i++) {
            AppDoTelefone app = apps.get(i);
            int cx = colunaX(telefone, i);
            int cy = linhaY(telefone, i);
            int iconeX = cx + (COLUNA - ICONE) / 2;
            Desenho.cartao(g, iconeX, cy, ICONE, ICONE, app.cor());
            g.blit(app.icone(), iconeX + 6, cy + 6, 0, 0, 16, 16, 16, 16);
            List<net.minecraft.util.FormattedCharSequence> nome = fonte.split(app.nome(), COLUNA);
            if (!nome.isEmpty()) {
                g.drawString(fonte, nome.get(0), cx + (COLUNA - fonte.width(nome.get(0))) / 2,
                        cy + ICONE + 3, Desenho.TEXTO, false);
            }
        }
    }

    private int colunaX(Telefone telefone, int indice) {
        return telefone.esquerda() + (telefone.largura() - COLUNAS * COLUNA) / 2
                + indice % COLUNAS * COLUNA;
    }

    private int linhaY(Telefone telefone, int indice) {
        return telefone.topo() + CARTAO + 8 + (indice / COLUNAS - primeiraLinha) * LINHA;
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        TelaDoTelefone tela = (TelaDoTelefone) telefone;
        if (tela.ehDono() && mouseY >= telefone.topo() + 3 && mouseY < telefone.topo() + 3 + CARTAO) {
            telefone.abrir(new PaginaDeAvisos());
            return true;
        }
        List<AppDoTelefone> apps = AppsDoTelefone.todos();
        for (int i = primeiraLinha * COLUNAS;
             i < apps.size() && i < (primeiraLinha + LINHAS_VISIVEIS) * COLUNAS; i++) {
            int cx = colunaX(telefone, i);
            int cy = linhaY(telefone, i);
            if (mouseX >= cx && mouseX < cx + COLUNA && mouseY >= cy && mouseY < cy + LINHA) {
                tela.abrirApp(apps.get(i));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean rolar(Telefone telefone, double quanto) {
        int linhas = (AppsDoTelefone.todos().size() + COLUNAS - 1) / COLUNAS;
        primeiraLinha = Math.max(0, Math.min(linhas - LINHAS_VISIVEIS,
                primeiraLinha - (int) Math.signum(quanto)));
        return true;
    }
}
