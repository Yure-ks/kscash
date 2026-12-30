package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** A confirmação de uma cobrança: pagar (com senha) ou recusar. */
final class BancoCobranca extends PaginaDoTelefone {
    private static final int PAGAR = 126;
    private static final int RECUSAR = 153;

    private final ContaDoBanco.Pendente cobranca;

    BancoCobranca(ContaDoBanco.Pendente cobranca) {
        this.cobranca = cobranca;
    }

    @Override
    public Component titulo() {
        return Component.translatable("kscash.banco.cobranca");
    }

    private boolean temSaldo(Telefone telefone) {
        ContaDoBanco conta = ((TelaDoTelefone) telefone).banco();
        return conta != null && conta.saldo() >= cobranca.valor();
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        ContaDoBanco conta = ((TelaDoTelefone) telefone).banco();
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;
        int meio = x + largura / 2;

        Desenho.grande(g, fonte, TextosDoBanco.dinheiro(cobranca.valor()), meio, y + 4, largura,
                Desenho.DESTAQUE);
        int linhaY = Desenho.paragrafo(g, fonte, Component.literal(cobranca.motivo()), x, y + 22,
                largura, 4, Desenho.TEXTO, true) + 4;
        linhaY = Desenho.paragrafo(g, fonte, Component.translatable("kscash.banco.cobrado_por",
                cobranca.origem()), x, linhaY, largura, 1, Desenho.APAGADO, true);
        if (!cobranca.recebedor().isEmpty()) {
            linhaY = Desenho.paragrafo(g, fonte, Component.translatable("kscash.banco.para",
                    cobranca.recebedor()), x, linhaY, largura, 1, Desenho.APAGADO, true);
        }
        Desenho.paragrafo(g, fonte, Component.translatable("kscash.banco.ate_dia",
                cobranca.venceNoDia()), x, linhaY, largura, 1, Desenho.APAGADO, true);
        if (conta != null) {
            Desenho.centrado(g, fonte, Component.translatable(
                    temSaldo(telefone) ? "kscash.banco.saldo_de" : "kscash.banco.saldo_falta",
                    TextosDoBanco.dinheiro(conta.saldo())), meio, y + 113,
                    temSaldo(telefone) ? Desenho.APAGADO : TextosDoBanco.SAIDA);
        }
        if (temSaldo(telefone)) {
            Toque.principal(g, fonte, Component.translatable("kscash.banco.pagar"), x, y + PAGAR,
                    largura, 22, mouseX, mouseY);
        }
        Toque.botao(g, fonte, Component.translatable("kscash.banco.recusar"), x, y + RECUSAR,
                largura, 20, mouseX, mouseY, TextosDoBanco.SAIDA);
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        int x = telefone.esquerda() + 4;
        int largura = telefone.largura() - 8;
        if (temSaldo(telefone)
                && Toque.dentro(mouseX, mouseY, x, telefone.topo() + PAGAR, largura, 22)) {
            telefone.abrir(new BancoSenha(
                    "cobranca:" + cobranca.id(),
                    Component.translatable("kscash.banco.pagar_valor",
                            TextosDoBanco.dinheiro(cobranca.valor())),
                    Component.literal(cobranca.motivo()),
                    (pedido, senha) -> PedidoDoBanco.pagar(pedido, cobranca.id(), senha),
                    (tela, resultado) -> {
                        tela.voltarAoApp();
                        tela.abrir(BancoRecibo.sucesso("kscash.banco.paga", cobranca.valor(),
                                List.of(Component.literal(cobranca.motivo()),
                                        TextosDoBanco.dia(resultado.tick()),
                                        Component.translatable("kscash.banco.codigo",
                                                resultado.codigo()))));
                    }));
            return true;
        }
        if (Toque.dentro(mouseX, mouseY, x, telefone.topo() + RECUSAR, largura, 20)) {
            telefone.abrir(new BancoRecusa(cobranca));
            return true;
        }
        return false;
    }
}
