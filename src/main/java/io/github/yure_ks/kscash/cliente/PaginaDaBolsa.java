package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.nucleo.Mercado;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Base das telas da KS Bolsa: mantém os preços em dia enquanto a tela está aberta. */
abstract class PaginaDaBolsa extends PaginaDoTelefone {

    @Override
    public void aoAbrir(Telefone telefone) {
        TelaDoTelefone tela = (TelaDoTelefone) telefone;
        tela.pedirBolsa();
        // O saldo vem junto, para saber quanto dá para comprar.
        tela.pedir(PedidoDoBanco.atualizar());
    }

    @Override
    public final void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        TelaDoTelefone tela = (TelaDoTelefone) telefone;
        tela.acompanharBolsa();
        Font fonte = Minecraft.getInstance().font;
        Mercado.Painel painel = tela.bolsa();
        if (painel == null) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.banco.carregando"),
                    telefone.esquerda() + telefone.largura() / 2, telefone.topo() + 60,
                    Desenho.APAGADO);
            return;
        }
        desenhar(g, tela, painel, fonte, mouseX, mouseY);
    }

    abstract void desenhar(GuiGraphics g, TelaDoTelefone tela, Mercado.Painel painel, Font fonte,
                           int mouseX, int mouseY);

    @Override
    public final boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        TelaDoTelefone tela = (TelaDoTelefone) telefone;
        Mercado.Painel painel = tela.bolsa();
        return painel != null && clicar(tela, painel, mouseX, mouseY);
    }

    boolean clicar(TelaDoTelefone tela, Mercado.Painel painel, double mouseX, double mouseY) {
        return false;
    }

    /** A empresa desta tela, ou null se ela saiu da lista. */
    static Mercado.Cotacao cotacao(Mercado.Painel painel, String id) {
        return painel == null ? null : painel.cotacoes().stream()
                .filter(c -> c.id().equals(id)).findFirst().orElse(null);
    }

    static String nome(Mercado.Painel painel, String id) {
        Mercado.Cotacao cotacao = cotacao(painel, id);
        return cotacao == null ? id : cotacao.nome();
    }
}
