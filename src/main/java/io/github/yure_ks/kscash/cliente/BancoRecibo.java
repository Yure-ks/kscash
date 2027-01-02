package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** O comprovante do que foi feito, ou o motivo de não ter sido. */
final class BancoRecibo extends PaginaDoTelefone {
    private static final int BOTAO = 152;

    private final boolean deuCerto;
    private final Component frase;
    private final Long valor;
    private final List<Component> linhas;
    /** O app em que a falha aconteceu; o comprovante tem título próprio. */
    private Component app = Component.translatable("kscash.app.ksbank");

    private BancoRecibo(boolean deuCerto, Component frase, Long valor, List<Component> linhas) {
        this.deuCerto = deuCerto;
        this.frase = frase;
        this.valor = valor;
        this.linhas = linhas;
    }

    static BancoRecibo sucesso(String chave, Long valor, List<Component> linhas) {
        return new BancoRecibo(true, Component.translatable(chave), valor, linhas);
    }

    static BancoRecibo falha(String chave) {
        return falha(Component.translatable(chave));
    }

    static BancoRecibo falha(Component frase) {
        return new BancoRecibo(false, frase, null, List.of());
    }

    BancoRecibo noApp(Component nome) {
        app = nome;
        return this;
    }

    @Override
    public Component titulo() {
        return deuCerto ? Component.translatable("kscash.banco.comprovante") : app;
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;
        int meio = x + largura / 2;

        // Um círculo com "certo" ou "errado".
        Desenho.cartao(g, meio - 11, y + 6, 22, 22,
                deuCerto ? Desenho.DESTAQUE : TextosDoBanco.SAIDA);
        int tinta = 0xFF10241D;
        if (deuCerto) {
            for (int i = 0; i < 4; i++) {
                g.fill(meio - 6 + i, y + 16 + i, meio - 4 + i, y + 18 + i, tinta);
            }
            for (int i = 0; i < 8; i++) {
                g.fill(meio - 2 + i, y + 19 - i, meio + i, y + 21 - i, tinta);
            }
        } else {
            for (int i = 0; i < 10; i++) {
                g.fill(meio - 5 + i, y + 12 + i, meio - 3 + i, y + 14 + i, tinta);
                g.fill(meio + 3 - i, y + 12 + i, meio + 5 - i, y + 14 + i, tinta);
            }
        }

        int linhaY = Desenho.paragrafo(g, fonte, frase, x, y + 36, largura, 4, Desenho.TEXTO, true);
        if (valor != null) {
            Desenho.grande(g, fonte, TextosDoBanco.dinheiro(valor), meio, linhaY + 4, largura,
                    Desenho.DESTAQUE);
            linhaY += 20;
        }
        linhaY += 4;
        for (Component linha : linhas) {
            linhaY = Desenho.paragrafo(g, fonte, linha, x, linhaY, largura, 2, Desenho.APAGADO,
                    true) + 1;
        }
        Toque.principal(g, fonte, Component.translatable("kscash.banco.ok"), x, y + BOTAO,
                largura, 20, mouseX, mouseY);
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        if (Toque.dentro(mouseX, mouseY, telefone.esquerda() + 4, telefone.topo() + BOTAO,
                telefone.largura() - 8, 20)) {
            ((TelaDoTelefone) telefone).voltarAoApp();
            return true;
        }
        return false;
    }
}
