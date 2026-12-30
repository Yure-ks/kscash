package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Saldo e os atalhos do KSbank. */
final class BancoInicio extends PaginaDoTelefone {
    private static final int BOTOES = 52;
    private static final int PASSO = 26;
    private static final int ALTURA = 22;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.app.ksbank");
    }

    @Override
    public void aoAbrir(Telefone telefone) {
        ((TelaDoTelefone) telefone).pedir(PedidoDoBanco.atualizar());
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        TelaDoTelefone tela = (TelaDoTelefone) telefone;
        Font fonte = Minecraft.getInstance().font;
        ContaDoBanco conta = tela.banco();
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;
        int meio = x + largura / 2;

        Desenho.cartao(g, x, y + 4, largura, 42, Desenho.CARTAO);
        Desenho.centrado(g, fonte, Component.translatable("kscash.banco.saldo"), meio, y + 10,
                Desenho.APAGADO);
        Desenho.grande(g, fonte, conta == null
                        ? Component.translatable("kscash.banco.carregando")
                        : TextosDoBanco.dinheiro(conta.saldo()),
                meio, y + 24, largura - 8, Desenho.DESTAQUE);

        int cobrancas = conta == null ? 0 : conta.cobrancas().size();
        Component[] botoes = {
                Component.translatable("kscash.banco.transferir"),
                Component.translatable("kscash.banco.extrato"),
                cobrancas == 0 ? Component.translatable("kscash.banco.cobrancas")
                        : Component.translatable("kscash.banco.cobrancas_n", cobrancas),
                Component.translatable("kscash.banco.minha_conta")};
        for (int i = 0; i < botoes.length; i++) {
            Toque.botao(g, fonte, botoes[i], x, y + BOTOES + i * PASSO, largura, ALTURA, mouseX,
                    mouseY, Desenho.TEXTO);
        }
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        if (((TelaDoTelefone) telefone).banco() == null) {
            return false;
        }
        for (int i = 0; i < 4; i++) {
            if (Toque.dentro(mouseX, mouseY, telefone.esquerda() + 4,
                    telefone.topo() + BOTOES + i * PASSO, telefone.largura() - 8, ALTURA)) {
                telefone.abrir(switch (i) {
                    case 0 -> new BancoDestinatario();
                    case 1 -> new BancoExtrato();
                    case 2 -> new BancoCobrancas();
                    default -> new BancoMinhaConta();
                });
                return true;
            }
        }
        return false;
    }
}
