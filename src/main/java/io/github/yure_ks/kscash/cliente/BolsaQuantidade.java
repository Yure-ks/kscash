package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.Dinheiro;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.nucleo.Mercado;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Quantas ações comprar ou vender, com o total calculado na hora. */
final class BolsaQuantidade extends PaginaDaBolsa {
    private static final int TECLADO = 44;
    private static final int TECLA = 17;
    private static final int BOTOES = 126;
    private static final String[] TECLAS =
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "←", "0", "Máx"};

    private final String id;
    private final boolean compra;
    private int quantidade;
    private String erro = "";

    BolsaQuantidade(String id, boolean compra) {
        this.id = id;
        this.compra = compra;
    }

    @Override
    public Component titulo() {
        return Component.translatable(
                compra ? "kscash.bolsa.comprar_acoes" : "kscash.bolsa.vender_acoes");
    }

    @Override
    void desenhar(GuiGraphics g, TelaDoTelefone tela, Mercado.Painel painel, Font fonte,
                  int mouseX, int mouseY) {
        int x = tela.esquerda() + 4;
        int y = tela.topo();
        int largura = tela.largura() - 8;
        int meio = x + largura / 2;
        Mercado.Cotacao c = cotacao(painel, id);
        if (c == null) {
            return;
        }
        Desenho.centrado(g, fonte, Component.literal(c.nome()), meio, y + 1, Desenho.APAGADO);
        Desenho.grande(g, fonte, TextosDaBolsa.acoes(quantidade), meio, y + 12, largura,
                Desenho.TEXTO);
        if (quantidade > 0 && (compra || quantidade <= c.posicao().quantidade())) {
            Desenho.centrado(g, fonte, compra
                    ? Component.translatable("kscash.bolsa.total", Dinheiro.formatar(
                    TextosDaBolsa.totalDeCompra(c, quantidade, painel.corretagem())))
                    : Component.translatable("kscash.bolsa.recebe", Dinheiro.formatar(
                    TextosDaBolsa.valorDeVenda(c, quantidade, painel.corretagem()))),
                    meio, y + 29, Desenho.DESTAQUE);
        } else {
            ContaDoBanco conta = tela.banco();
            Component dica = !compra
                    ? Component.translatable("kscash.bolsa.voce_tem",
                    TextosDaBolsa.acoes(c.posicao().quantidade()))
                    : conta == null ? Component.empty()
                    : Component.translatable("kscash.banco.saldo_de",
                    TextosDoBanco.dinheiro(conta.saldo()));
            Desenho.centrado(g, fonte, dica, meio, y + 29, Desenho.APAGADO);
        }
        Toque.teclado(g, fonte, TECLAS, meio, y + TECLADO, TECLA, mouseX, mouseY);
        Toque.principal(g, fonte, Component.translatable("kscash.banco.continuar"), x,
                y + BOTOES, largura, 20, mouseX, mouseY);
        if (!erro.isEmpty()) {
            Desenho.paragrafo(g, fonte, Component.translatable(erro), x, y + BOTOES + 24,
                    largura, 2, Desenho.ERRO, true);
        }
    }

    @Override
    boolean clicar(TelaDoTelefone tela, Mercado.Painel painel, double mouseX, double mouseY) {
        String tecla = Toque.tecla(TECLAS, tela.esquerda() + tela.largura() / 2,
                tela.topo() + TECLADO, TECLA, mouseX, mouseY);
        if (tecla != null) {
            switch (tecla) {
                case "←" -> apagar();
                case "Máx" -> {
                    Mercado.Cotacao c = cotacao(painel, id);
                    if (c != null) {
                        quantidade = maximo(tela, painel, c);
                        erro = "";
                    }
                }
                default -> acrescentar(tecla.charAt(0) - '0');
            }
            return true;
        }
        if (Toque.dentro(mouseX, mouseY, tela.esquerda() + 4, tela.topo() + BOTOES,
                tela.largura() - 8, 20)) {
            continuar(tela);
            return true;
        }
        return false;
    }

    /** O máximo que dá para vender, ou para comprar com o saldo. */
    private int maximo(TelaDoTelefone tela, Mercado.Painel painel, Mercado.Cotacao c) {
        if (!compra) {
            return Math.min(c.posicao().quantidade(), Mercado.MAXIMO_POR_ORDEM);
        }
        long saldo = tela.banco() == null ? 0 : tela.banco().saldo();
        int menor = 0;
        int maior = Math.min(Mercado.MAXIMO_POR_ORDEM, Mercado.MAXIMO_EMITIDAS - c.emitidas());
        while (menor < maior) {
            int meio = (menor + maior + 1) / 2;
            if (TextosDaBolsa.totalDeCompra(c, meio, painel.corretagem()) <= saldo) {
                menor = meio;
            } else {
                maior = meio - 1;
            }
        }
        return menor;
    }

    @Override
    public boolean digitar(Telefone telefone, char caractere) {
        if (caractere < '0' || caractere > '9') {
            return false;
        }
        acrescentar(caractere - '0');
        return true;
    }

    @Override
    public boolean apertar(Telefone telefone, int tecla) {
        if (tecla == GLFW.GLFW_KEY_BACKSPACE) {
            apagar();
            return true;
        }
        if (tecla == GLFW.GLFW_KEY_ENTER || tecla == GLFW.GLFW_KEY_KP_ENTER) {
            continuar((TelaDoTelefone) telefone);
            return true;
        }
        return false;
    }

    private void acrescentar(int numero) {
        int nova = quantidade * 10 + numero;
        if (nova <= Mercado.MAXIMO_POR_ORDEM) {
            quantidade = nova;
            erro = "";
        } else {
            erro = "kscash.bolsa.maximo_por_vez";
        }
    }

    private void apagar() {
        quantidade /= 10;
        erro = "";
    }

    private void continuar(TelaDoTelefone tela) {
        Mercado.Painel painel = tela.bolsa();
        Mercado.Cotacao c = cotacao(painel, id);
        if (c == null) {
            return;
        }
        if (quantidade == 0) {
            erro = "kscash.bolsa.sem_quantidade";
        } else if (!compra && quantidade > c.posicao().quantidade()) {
            erro = "kscash.resultado.sem_acoes";
        } else if (compra && (tela.banco() == null
                || TextosDaBolsa.totalDeCompra(c, quantidade, painel.corretagem())
                > tela.banco().saldo())) {
            erro = "kscash.resultado.saldo_insuficiente";
        } else {
            tela.abrir(new BolsaConfirmacao(id, compra, quantidade));
        }
    }
}
