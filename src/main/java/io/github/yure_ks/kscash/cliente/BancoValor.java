package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.Destinatarios;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** O valor é digitado como nos bancos: os números entram pelos centavos. */
final class BancoValor extends PaginaDoTelefone {
    private static final int TECLADO = 43;
    private static final int TECLA = 18;
    private static final int CONTINUAR = 130;
    /** K$ 1.000.000.000,00, o máximo por operação. */
    private static final long MAXIMO = 100_000_000_000L;

    private final Destinatarios.Pessoa destino;
    private long centavos;
    private String erro = "";

    BancoValor(Destinatarios.Pessoa destino) {
        this.destino = destino;
    }

    @Override
    public Component titulo() {
        return Component.translatable("kscash.banco.quanto");
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        ContaDoBanco conta = ((TelaDoTelefone) telefone).banco();
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;
        int meio = x + largura / 2;

        Desenho.centrado(g, fonte, Component.translatable("kscash.banco.para", destino.nome()),
                meio, y + 3, Desenho.APAGADO);
        Desenho.grande(g, fonte, TextosDoBanco.dinheiro(centavos), meio, y + 15, largura,
                Desenho.TEXTO);
        if (conta != null) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.banco.saldo_de",
                    TextosDoBanco.dinheiro(conta.saldo())), meio, y + 31, Desenho.APAGADO);
        }
        Toque.teclado(g, fonte, Toque.TECLADO_DE_VALOR, meio, y + TECLADO, TECLA, mouseX, mouseY);
        Toque.principal(g, fonte, Component.translatable("kscash.banco.continuar"), x,
                y + CONTINUAR, largura, 20, mouseX, mouseY);
        if (!erro.isEmpty()) {
            Desenho.paragrafo(g, fonte, Component.translatable(erro), x, y + CONTINUAR + 25,
                    largura, 2, Desenho.ERRO, true);
        }
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        String tecla = Toque.tecla(Toque.TECLADO_DE_VALOR,
                telefone.esquerda() + telefone.largura() / 2, telefone.topo() + TECLADO, TECLA,
                mouseX, mouseY);
        if (tecla != null) {
            if (tecla.equals("←")) {
                apagar();
            } else {
                for (char numero : tecla.toCharArray()) {
                    acrescentar(numero - '0');
                }
            }
            return true;
        }
        if (Toque.dentro(mouseX, mouseY, telefone.esquerda() + 4, telefone.topo() + CONTINUAR,
                telefone.largura() - 8, 20)) {
            continuar(telefone);
            return true;
        }
        return false;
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
            continuar(telefone);
            return true;
        }
        return false;
    }

    private void acrescentar(int numero) {
        long novo = centavos * 10 + numero;
        if (novo <= MAXIMO) {
            centavos = novo;
            erro = "";
        }
    }

    private void apagar() {
        centavos /= 10;
        erro = "";
    }

    private void continuar(Telefone telefone) {
        ContaDoBanco conta = ((TelaDoTelefone) telefone).banco();
        if (centavos == 0) {
            erro = "kscash.banco.erro.sem_valor";
        } else if (conta == null || centavos > conta.saldo()) {
            erro = "kscash.resultado.saldo_insuficiente";
        } else {
            telefone.abrir(new BancoConfirmacao(destino, centavos));
        }
    }
}
