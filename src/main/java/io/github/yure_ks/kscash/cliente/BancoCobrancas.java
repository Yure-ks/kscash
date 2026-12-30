package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** As cobranças esperando a resposta do jogador. */
final class BancoCobrancas extends PaginaDoTelefone {
    private static final int LINHA = 29;

    private int rolagem;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.banco.cobrancas");
    }

    private static List<ContaDoBanco.Pendente> pendentes(Telefone telefone) {
        ContaDoBanco conta = ((TelaDoTelefone) telefone).banco();
        return conta == null ? List.of() : conta.cobrancas();
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        int x = telefone.esquerda() + 4;
        int y = telefone.topo() + 3;
        int largura = telefone.largura() - 8;
        List<ContaDoBanco.Pendente> pendentes = pendentes(telefone);
        rolagem = Math.max(0, Math.min(rolagem, pendentes.size() * LINHA - telefone.altura() + 3));
        if (pendentes.isEmpty()) {
            Desenho.paragrafo(g, fonte, Component.translatable("kscash.banco.sem_cobrancas"), x,
                    y + 40, largura, 3, Desenho.APAGADO, true);
        }
        for (int i = 0; i < pendentes.size(); i++) {
            ContaDoBanco.Pendente cobranca = pendentes.get(i);
            int linhaY = y + i * LINHA - rolagem;
            Desenho.cartao(g, x, linhaY, largura, LINHA - 2, Desenho.CARTAO);
            Desenho.linha(g, fonte, cobranca.motivo(), x + 5, linhaY + 4, largura - 10,
                    Desenho.TEXTO);
            Desenho.texto(g, fonte, Component.translatable("kscash.banco.ate_dia",
                    cobranca.venceNoDia()), x + 5, linhaY + 15, Desenho.APAGADO);
            Component valor = TextosDoBanco.dinheiro(cobranca.valor());
            Desenho.texto(g, fonte, valor, x + largura - 5 - fonte.width(valor), linhaY + 15,
                    Desenho.DESTAQUE);
        }
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        int indice = (int) Math.floor((mouseY - telefone.topo() - 3 + rolagem) / LINHA);
        List<ContaDoBanco.Pendente> pendentes = pendentes(telefone);
        if (indice >= 0 && indice < pendentes.size()) {
            telefone.abrir(new BancoCobranca(pendentes.get(indice)));
            return true;
        }
        return false;
    }

    @Override
    public boolean rolar(Telefone telefone, double quanto) {
        rolagem = Math.max(0, rolagem - (int) (quanto * 15));
        return true;
    }
}
