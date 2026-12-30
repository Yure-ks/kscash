package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Informações da conta e troca de senha. */
final class BancoMinhaConta extends PaginaDoTelefone {
    private static final int TROCAR = 140;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.banco.minha_conta");
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        ContaDoBanco conta = ((TelaDoTelefone) telefone).banco();
        if (conta == null) {
            return;
        }
        int x = telefone.esquerda() + 4;
        int y = telefone.topo() + 4;
        int largura = telefone.largura() - 8;
        String[][] campos = {
                {"kscash.banco.titular", conta.nome()},
                {"kscash.banco.codigo_da_conta", conta.codigo()},
                {"kscash.banco.saldo", TextosDoBanco.dinheiro(conta.saldo()).getString()}};
        for (String[] campo : campos) {
            Desenho.cartao(g, x, y, largura, 28, Desenho.CARTAO);
            Desenho.texto(g, fonte, Component.translatable(campo[0]), x + 5, y + 4,
                    Desenho.APAGADO);
            Desenho.linha(g, fonte, campo[1], x + 5, y + 16, largura - 10, Desenho.TEXTO);
            y += 32;
        }
        if (telefone.ehDono()) {
            Toque.botao(g, fonte, Component.translatable("kscash.banco.trocar_senha"), x,
                    telefone.topo() + TROCAR, largura, 22, mouseX, mouseY, Desenho.TEXTO);
        }
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        if (telefone.ehDono() && Toque.dentro(mouseX, mouseY, telefone.esquerda() + 4,
                telefone.topo() + TROCAR, telefone.largura() - 8, 22)) {
            telefone.abrir(new BancoTrocarSenha());
            return true;
        }
        return false;
    }
}
