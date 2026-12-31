package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.KSCash;
import io.github.yure_ks.kscash.api.cliente.AppDoTelefone;
import io.github.yure_ks.kscash.conteudo.NotaItem;
import io.github.yure_ks.kscash.nucleo.Cedulas;
import io.github.yure_ks.kscash.rede.EstadoDoTelefone;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import io.github.yure_ks.kscash.rede.PedidoDoCaixa;
import io.github.yure_ks.kscash.rede.PedidoDoTelefone;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * A tela do Caixa Eletrônico KS. Usa as telas do KSbank dentro de uma moldura de caixa, e
 * tudo o que ela pede ao servidor vai marcado como vindo do caixa.
 */
final class TelaDoCaixa extends TelaDoTelefone {
    private static final int LADO = 20;
    private static final int METAL = 0xFF6B7280;
    private static final int METAL_ESCURO = 0xFF3F444E;
    private static final int MOLDURA = 0xFF22262C;

    /** Não é um app do telefone: só serve para reaproveitar a tela de senha. */
    private static final AppDoTelefone CAIXA = new AppDoTelefone(
            ResourceLocation.fromNamespaceAndPath(KSCash.MOD_ID, "caixa"),
            Component.translatable("kscash.caixa.titulo"),
            ResourceLocation.fromNamespaceAndPath(KSCash.MOD_ID, "textures/gui/app/ksbank.png"),
            0xFF0F6E56, true, PaginaDoCaixa::new);

    /** Para a ferramenta que fotografa as telas, que não tem jogador. */
    private int[] notasDeExemplo;

    TelaDoCaixa(EstadoDoTelefone estado, Consumer<Object> envio) {
        super(Component.translatable("block.kscash.caixa_eletronico"), estado, envio);
        abrirApp(CAIXA);
    }

    @Override
    void pedir(Object pedido) {
        if (pedido instanceof PedidoDoBanco banco) {
            super.pedir(banco.peloCaixa());
        } else if (pedido instanceof PedidoDoTelefone telefone) {
            // A tela de senha e o botão de sair falam como telefone.
            switch (telefone.acao()) {
                case CRIAR_SENHA -> super.pedir(
                        new PedidoDoCaixa(PedidoDoCaixa.Acao.CRIAR_SENHA, telefone.senha()));
                case ENTRAR -> super.pedir(
                        new PedidoDoCaixa(PedidoDoCaixa.Acao.ENTRAR, telefone.senha()));
                case FECHAR -> super.pedir(new PedidoDoCaixa(PedidoDoCaixa.Acao.FECHAR, ""));
                default -> {
                }
            }
        }
    }

    @Override
    int paginasAteOApp() {
        return 1;
    }

    @Override
    void perderAcesso(AppDoTelefone app) {
        recomecar(app);
    }

    /** Quantas notas com série há no inventário, na ordem de {@link Cedulas#VALORES}. */
    int[] notas() {
        if (notasDeExemplo != null) {
            return notasDeExemplo;
        }
        int[] tem = new int[Cedulas.VALORES.size()];
        if (minecraft == null || minecraft.player == null) {
            return tem;
        }
        List<ItemStack> itens = new ArrayList<>(minecraft.player.getInventory().items);
        itens.addAll(minecraft.player.getInventory().offhand);
        for (ItemStack item : itens) {
            if (item.getItem() instanceof NotaItem nota && NotaItem.serie(item).isPresent()) {
                tem[Cedulas.VALORES.indexOf(nota.valor())] += item.getCount();
            }
        }
        return tem;
    }

    void usarNotasDeExemplo(int[] notas) {
        notasDeExemplo = notas;
    }

    @Override
    void desenharAparelho(GuiGraphics g, int x, int y) {
        Desenho.cartao(g, x - LADO, y - 3, LARGURA + 2 * LADO, ALTURA + 6, METAL_ESCURO);
        Desenho.cartao(g, x - LADO + 2, y - 1, LARGURA + 2 * LADO - 4, ALTURA + 2, METAL);
        Desenho.cartao(g, x, y, LARGURA, ALTURA, MOLDURA);
        Desenho.cartao(g, x + BORDA, y + BORDA, largura(), ALTURA - 2 * BORDA, Desenho.TELA);
        // Teclas dos lados, como nos caixas de verdade, e a fenda por onde saem as notas.
        for (int i = 0; i < 4; i++) {
            int teclaY = y + 62 + i * 28;
            Desenho.cartao(g, x - 14, teclaY, 9, 12, METAL_ESCURO);
            Desenho.cartao(g, x + LARGURA + 5, teclaY, 9, 12, METAL_ESCURO);
        }
        g.fill(x - 16, y + 196, x - 4, y + 199, 0xFF101214);
        g.fill(x + LARGURA + 4, y + 196, x + LARGURA + 16, y + 199, Desenho.DESTAQUE);
    }

    @Override
    void desenharNavegacao(GuiGraphics g) {
        int y = navegacaoY() + 5;
        Desenho.centrado(g, font, Component.translatable("kscash.caixa.voltar"),
                esquerda() + largura() / 4, y, Desenho.APAGADO);
        Desenho.centrado(g, font, Component.translatable("kscash.caixa.sair"),
                esquerda() + largura() * 3 / 4, y, Desenho.APAGADO);
    }

    @Override
    void botaoDaDireita() {
        onClose();
    }
}
