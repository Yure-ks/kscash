package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import io.github.yure_ks.kscash.rede.PedidoDoTelefone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Todos os avisos, do mais novo para o mais antigo. A roda do mouse rola a lista. */
final class PaginaDeAvisos extends PaginaDoTelefone {
    private int rolagem;
    private int alturaTotal;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.tela.avisos");
    }

    @Override
    public void aoAbrir(Telefone telefone) {
        TelaDoTelefone tela = (TelaDoTelefone) telefone;
        if (tela.estado().naoLidos() > 0) {
            tela.pedir(new PedidoDoTelefone(PedidoDoTelefone.Acao.MARCAR_LIDOS));
            tela.avisosLidos();
        }
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        List<CaixaDeAvisos.Aviso> avisos = ((TelaDoTelefone) telefone).estado().avisos();
        int x = telefone.esquerda() + 4;
        int largura = telefone.largura() - 8;
        int y = telefone.topo() + 2 - rolagem;
        if (avisos.isEmpty()) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.tela.sem_avisos"),
                    telefone.esquerda() + telefone.largura() / 2, y + 30, Desenho.APAGADO);
        }
        int inicio = y;
        for (CaixaDeAvisos.Aviso aviso : avisos) {
            Component texto = TextoDosAvisos.texto(aviso);
            int linhas = Math.min(4, fonte.split(texto, largura - 10).size());
            int altura = 16 + linhas * Desenho.ALTURA_DA_LINHA;
            Desenho.cartao(g, x, y, largura, altura, Desenho.CARTAO);
            Desenho.texto(g, fonte, Component.translatable("kscash.tela.dia",
                    aviso.tick() / 24_000), x + 5, y + 4, Desenho.APAGADO);
            Desenho.paragrafo(g, fonte, texto, x + 5, y + 14, largura - 10, 4, Desenho.TEXTO, false);
            y += altura + 3;
        }
        alturaTotal = y - inicio;
    }

    @Override
    public boolean rolar(Telefone telefone, double quanto) {
        int limite = Math.max(0, alturaTotal - telefone.altura());
        rolagem = Math.max(0, Math.min(limite, rolagem - (int) (quanto * 14)));
        return true;
    }
}
