package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.Dinheiro;
import io.github.yure_ks.kscash.nucleo.Mercado;
import io.github.yure_ks.kscash.rede.PedidoDaBolsa;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Mostra o que vai acontecer antes de pedir a senha. */
final class BolsaConfirmacao extends PaginaDaBolsa {
    private static final int CONFIRMAR = 122;
    private static final int CANCELAR = 148;
    /** Quanto o preço pode piorar, em %, entre a confirmação e a senha. */
    private static final int FOLGA = 1;

    private final String id;
    private final boolean compra;
    private final int quantidade;

    BolsaConfirmacao(String id, boolean compra, int quantidade) {
        this.id = id;
        this.compra = compra;
        this.quantidade = quantidade;
    }

    @Override
    public Component titulo() {
        return Component.translatable(
                compra ? "kscash.bolsa.confirmar_compra" : "kscash.bolsa.confirmar_venda");
    }

    private long total(Mercado.Painel painel, Mercado.Cotacao c) {
        return compra ? TextosDaBolsa.totalDeCompra(c, quantidade, painel.corretagem())
                : TextosDaBolsa.valorDeVenda(c, quantidade, painel.corretagem());
    }

    private boolean possivel(Mercado.Painel painel, Mercado.Cotacao c) {
        return c != null && !painel.pausada()
                && (compra ? c.negociavel() : quantidade <= c.posicao().quantidade());
    }

    @Override
    void desenhar(GuiGraphics g, TelaDoTelefone tela, Mercado.Painel painel, Font fonte,
                  int mouseX, int mouseY) {
        int x = tela.esquerda() + 4;
        int y = tela.topo();
        int largura = tela.largura() - 8;
        int meio = x + largura / 2;
        Mercado.Cotacao c = cotacao(painel, id);
        if (!possivel(painel, c)) {
            Desenho.paragrafo(g, fonte, Component.translatable("kscash.resultado.bolsa_fechada"),
                    x, y + 40, largura, 3, Desenho.APAGADO, true);
        } else {
            long total = total(painel, c);
            long bruto = compra ? Mercado.custo(c.base(), c.emitidas(), quantidade)
                    : Mercado.custo(c.base(), c.emitidas() - quantidade, quantidade);
            Desenho.centrado(g, fonte, Component.translatable(
                    compra ? "kscash.bolsa.vai_comprar" : "kscash.bolsa.vai_vender",
                    TextosDaBolsa.acoes(quantidade)), meio, y + 4, Desenho.TEXTO);
            Desenho.centrado(g, fonte, Component.literal(c.nome()), meio, y + 15, Desenho.TEXTO);
            linha(g, fonte, "kscash.bolsa.preco_das_acoes", bruto, x, y + 34, largura);
            linha(g, fonte, "kscash.bolsa.corretagem", Mercado.taxa(bruto, painel.corretagem()),
                    x, y + 45, largura);
            Desenho.centrado(g, fonte, Component.translatable(
                    compra ? "kscash.bolsa.voce_paga" : "kscash.bolsa.voce_recebe"), meio,
                    y + 62, Desenho.APAGADO);
            Desenho.grande(g, fonte, TextosDoBanco.dinheiro(total), meio, y + 74, largura,
                    Desenho.DESTAQUE);
            Desenho.paragrafo(g, fonte, Component.translatable("kscash.bolsa.folga", FOLGA),
                    x, y + 94, largura, 2, Desenho.APAGADO, true);
            Toque.principal(g, fonte, Component.translatable("kscash.banco.confirmar"), x,
                    y + CONFIRMAR, largura, 22, mouseX, mouseY);
        }
        Toque.botao(g, fonte, Component.translatable("kscash.banco.cancelar"), x, y + CANCELAR,
                largura, 20, mouseX, mouseY, Desenho.APAGADO);
    }

    private static void linha(GuiGraphics g, Font fonte, String chave, long valor, int x, int y,
                              int largura) {
        Desenho.texto(g, fonte, Component.translatable(chave), x, y, Desenho.APAGADO);
        String texto = Dinheiro.formatar(valor);
        g.drawString(fonte, texto, x + largura - fonte.width(texto), y, Desenho.TEXTO, false);
    }

    @Override
    boolean clicar(TelaDoTelefone tela, Mercado.Painel painel, double mouseX, double mouseY) {
        int x = tela.esquerda() + 4;
        int largura = tela.largura() - 8;
        if (Toque.dentro(mouseX, mouseY, x, tela.topo() + CANCELAR, largura, 20)) {
            tela.voltarAoApp();
            return true;
        }
        Mercado.Cotacao c = cotacao(painel, id);
        if (possivel(painel, c)
                && Toque.dentro(mouseX, mouseY, x, tela.topo() + CONFIRMAR, largura, 22)) {
            pedirSenha(tela, c, total(painel, c));
            return true;
        }
        return false;
    }

    private void pedirSenha(TelaDoTelefone tela, Mercado.Cotacao c, long total) {
        long limite = compra ? total + total * FOLGA / 100 : total - total * FOLGA / 100;
        String nome = c.nome();
        Component app = Component.translatable("kscash.app.ksbolsa");
        tela.abrir(new BancoSenha(
                "bolsa:" + compra + ":" + id + ":" + quantidade + ":" + limite,
                "kscash.bolsa.enviando",
                Component.translatable(compra ? "kscash.bolsa.comprar_n" : "kscash.bolsa.vender_n",
                        TextosDaBolsa.acoes(quantidade)),
                Component.literal(nome),
                (pedido, senha) -> compra
                        ? PedidoDaBolsa.comprar(pedido, id, quantidade, limite, senha)
                        : PedidoDaBolsa.vender(pedido, id, quantidade, limite, senha),
                (quem, resultado) -> {
                    List<Component> linhas = List.of(
                            TextosDaBolsa.acoes(quantidade),
                            Component.literal(nome),
                            TextosDoBanco.dia(resultado.tick()),
                            Component.translatable("kscash.banco.codigo", resultado.codigo()));
                    quem.voltarAoApp();
                    quem.abrir(BancoRecibo.sucesso(
                            compra ? "kscash.bolsa.comprado" : "kscash.bolsa.vendido",
                            resultado.valor(), linhas));
                }).noApp(app));
    }
}
