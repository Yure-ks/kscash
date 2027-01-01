package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.conteudo.CartaoKSItem;
import io.github.yure_ks.kscash.nucleo.Cartoes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/** O cartão aberto na tela: a cabeça do dono, o nickname e o número fictício. */
public final class TelaDoCartao extends Screen {
    private static final int LARGURA = 186;
    private static final int ALTURA = 118;

    private final UUID dono;
    private final String nome;
    private final String numero;

    TelaDoCartao(UUID dono, String nome, String numero) {
        super(Component.translatable("item.kscash.cartao_ks"));
        this.dono = dono;
        this.nome = nome;
        this.numero = numero;
    }

    /** Chamado no cliente ao usar o item. */
    public static void abrir(ItemStack item) {
        Minecraft jogo = Minecraft.getInstance();
        CartaoKSItem.dono(item).ifPresentOrElse(
                dono -> jogo.setScreen(new TelaDoCartao(dono, CartaoKSItem.nomeDoDono(item),
                        CartaoKSItem.numero(item))),
                () -> {
                    if (jogo.player != null) {
                        jogo.player.displayClientMessage(
                                Component.translatable("kscash.cartao.sem_dono"), true);
                    }
                });
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float parcial) {
        renderBackground(g);
        int x = (width - LARGURA) / 2;
        int y = (height - ALTURA) / 2;

        Desenho.cartao(g, x, y, LARGURA, ALTURA, 0xFF0A4D3C);
        Desenho.cartao(g, x + 2, y + 2, LARGURA - 4, ALTURA - 4, 0xFF0F6E56);
        Desenho.texto(g, font, Component.literal("KSbank"), x + 14, y + 12, Desenho.TEXTO);
        Component moeda = Component.literal("K$");
        Desenho.texto(g, font, moeda, x + LARGURA - 14 - font.width(moeda), y + 12,
                Desenho.DESTAQUE);

        // O chip.
        Desenho.cartao(g, x + 14, y + 32, 24, 18, 0xFFD9B45B);
        g.fill(x + 14, y + 40, x + 38, y + 41, 0xFF8C7130);
        g.fill(x + 22, y + 32, x + 23, y + 50, 0xFF8C7130);
        g.fill(x + 30, y + 32, x + 31, y + 50, 0xFF8C7130);

        Desenho.grande(g, font, Component.literal(Cartoes.formatar(numero)), x + LARGURA / 2,
                y + 62, LARGURA - 28, Desenho.TEXTO);

        PlayerFaceRenderer.draw(g, pele(), x + 14, y + ALTURA - 40, 28);
        Desenho.linha(g, font, nome, x + 50, y + ALTURA - 30, LARGURA - 64, Desenho.TEXTO);

        Desenho.centrado(g, font, Component.translatable("kscash.cartao.fechar"), width / 2,
                y + ALTURA + 8, Desenho.APAGADO);
    }

    /** A aparência de quem está no servidor; senão, a padrão do Minecraft. */
    private ResourceLocation pele() {
        if (minecraft != null && minecraft.getConnection() != null) {
            PlayerInfo jogador = minecraft.getConnection().getPlayerInfo(dono);
            if (jogador != null) {
                return jogador.getSkinLocation();
            }
        }
        return DefaultPlayerSkin.getDefaultSkin(dono);
    }

    @Override
    public boolean keyPressed(int tecla, int codigo, int modificadores) {
        if (minecraft != null && minecraft.options.keyInventory.matches(tecla, codigo)) {
            onClose();
            return true;
        }
        return super.keyPressed(tecla, codigo, modificadores);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
