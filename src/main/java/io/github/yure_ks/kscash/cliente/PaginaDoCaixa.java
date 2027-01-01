package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** O menu do caixa: saldo e o que dá para fazer. */
final class PaginaDoCaixa extends PaginaDoTelefone {
    private static final String[] BOTOES = {"kscash.caixa.sacar", "kscash.caixa.depositar",
            "kscash.banco.extrato", "kscash.banco.transferir", "kscash.banco.trocar_senha",
            "kscash.caixa.segunda_via"};
    private static final int PRIMEIRO = 42;
    private static final int PASSO = 22;
    private static final int ALTURA = 20;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.caixa.titulo");
    }

    @Override
    public void aoAbrir(Telefone telefone) {
        ((TelaDoTelefone) telefone).pedir(PedidoDoBanco.atualizar());
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        ContaDoBanco conta = ((TelaDoTelefone) telefone).banco();
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;
        int meio = x + largura / 2;

        Desenho.cartao(g, x, y + 2, largura, 37, Desenho.CARTAO);
        Desenho.centrado(g, fonte, Component.translatable("kscash.banco.saldo"), meio, y + 7,
                Desenho.APAGADO);
        Desenho.grande(g, fonte, conta == null
                        ? Component.translatable("kscash.banco.carregando")
                        : TextosDoBanco.dinheiro(conta.saldo()),
                meio, y + 20, largura - 8, Desenho.DESTAQUE);
        for (int i = 0; i < BOTOES.length; i++) {
            Toque.botao(g, fonte, Component.translatable(BOTOES[i]), x, y + PRIMEIRO + i * PASSO,
                    largura, ALTURA, mouseX, mouseY, Desenho.TEXTO);
        }
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        if (((TelaDoTelefone) telefone).banco() == null) {
            return false;
        }
        for (int i = 0; i < BOTOES.length; i++) {
            if (Toque.dentro(mouseX, mouseY, telefone.esquerda() + 4,
                    telefone.topo() + PRIMEIRO + i * PASSO, telefone.largura() - 8, ALTURA)) {
                telefone.abrir(switch (i) {
                    case 0 -> new CaixaSaque();
                    case 1 -> new CaixaDeposito();
                    case 2 -> new BancoExtrato();
                    case 3 -> new BancoDestinatario();
                    case 4 -> new BancoTrocarSenha();
                    default -> new CaixaSegundaVia();
                });
                return true;
            }
        }
        return false;
    }
}
