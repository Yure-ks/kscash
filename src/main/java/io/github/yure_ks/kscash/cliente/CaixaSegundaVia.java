package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Pedir outro cartão: avisa que o anterior deixa de valer antes de pedir a senha. */
final class CaixaSegundaVia extends PaginaDoTelefone {
    private static final int CONFIRMAR = 112;
    private static final int CANCELAR = 140;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.caixa.segunda_via");
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;

        int linhaY = Desenho.paragrafo(g, fonte,
                Component.translatable("kscash.caixa.segunda_via_aviso"), x, y + 16, largura, 4,
                Desenho.TEXTO, true);
        Desenho.paragrafo(g, fonte, Component.translatable("kscash.caixa.segunda_via_preco"), x,
                linhaY + 10, largura, 3, Desenho.APAGADO, true);
        Toque.principal(g, fonte, Component.translatable("kscash.banco.confirmar"), x,
                y + CONFIRMAR, largura, 22, mouseX, mouseY);
        Toque.botao(g, fonte, Component.translatable("kscash.banco.cancelar"), x, y + CANCELAR,
                largura, 20, mouseX, mouseY, Desenho.APAGADO);
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        int x = telefone.esquerda() + 4;
        int largura = telefone.largura() - 8;
        if (Toque.dentro(mouseX, mouseY, x, telefone.topo() + CONFIRMAR, largura, 22)) {
            pedirSenha(telefone);
            return true;
        }
        if (Toque.dentro(mouseX, mouseY, x, telefone.topo() + CANCELAR, largura, 20)) {
            ((TelaDoTelefone) telefone).voltarAoApp();
            return true;
        }
        return false;
    }

    @Override
    public boolean apertar(Telefone telefone, int tecla) {
        if (tecla == GLFW.GLFW_KEY_ENTER || tecla == GLFW.GLFW_KEY_KP_ENTER) {
            pedirSenha(telefone);
            return true;
        }
        return false;
    }

    private void pedirSenha(Telefone telefone) {
        telefone.abrir(new BancoSenha("segunda_via", "kscash.caixa.pedindo_cartao",
                Component.translatable("kscash.caixa.segunda_via"),
                Component.translatable("kscash.caixa.cartao_novo"),
                PedidoDoBanco::segundaVia,
                (tela, resultado) -> {
                    tela.voltarAoApp();
                    tela.abrir(BancoRecibo.sucesso("kscash.caixa.segunda_via_feita", null,
                            List.of(Component.translatable("kscash.caixa.segunda_via_pegue"))));
                }));
    }
}
