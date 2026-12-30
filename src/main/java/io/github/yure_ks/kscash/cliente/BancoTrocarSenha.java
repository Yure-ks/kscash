package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import io.github.yure_ks.kscash.rede.ResultadoDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.UUID;

/** Senha atual, nova senha e a nova de novo. */
final class BancoTrocarSenha extends PaginaDoTelefone implements EsperaResultado {
    private static final String[] PASSOS =
            {"kscash.banco.senha_atual", "kscash.banco.nova_senha", "kscash.banco.repita_nova"};
    private static final int TECLADO = 55;
    private static final int TECLA = 19;

    private final UUID pedido = UUID.randomUUID();
    private final String[] senhas = new String[3];
    private int passo;
    private String digitado = "";
    private Component erro;
    private boolean esperando;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.banco.trocar_senha");
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;
        int meio = x + largura / 2;

        Desenho.paragrafo(g, fonte, Component.translatable(PASSOS[passo]), x, y + 12, largura, 2,
                Desenho.TEXTO, true);
        Toque.pontos(g, meio, y + 38, digitado.length());
        Toque.teclado(g, fonte, Toque.TECLADO_DE_SENHA, meio, y + TECLADO, TECLA, mouseX, mouseY);
        if (erro != null) {
            Desenho.paragrafo(g, fonte, erro, x, y + TECLADO + 4 * TECLA + 14, largura, 2,
                    Desenho.ERRO, true);
        }
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        String tecla = Toque.tecla(Toque.TECLADO_DE_SENHA,
                telefone.esquerda() + telefone.largura() / 2, telefone.topo() + TECLADO, TECLA,
                mouseX, mouseY);
        if (tecla == null) {
            return false;
        }
        switch (tecla) {
            case "←" -> apagar();
            case "OK" -> avancar((TelaDoTelefone) telefone);
            default -> acrescentar(tecla.charAt(0));
        }
        return true;
    }

    @Override
    public boolean digitar(Telefone telefone, char caractere) {
        if (caractere < '0' || caractere > '9') {
            return false;
        }
        acrescentar(caractere);
        return true;
    }

    @Override
    public boolean apertar(Telefone telefone, int tecla) {
        if (tecla == GLFW.GLFW_KEY_BACKSPACE) {
            apagar();
            return true;
        }
        if (tecla == GLFW.GLFW_KEY_ENTER || tecla == GLFW.GLFW_KEY_KP_ENTER) {
            avancar((TelaDoTelefone) telefone);
            return true;
        }
        return false;
    }

    private void acrescentar(char numero) {
        if (digitado.length() < 6 && !esperando) {
            digitado += numero;
            erro = null;
        }
    }

    private void apagar() {
        if (!digitado.isEmpty()) {
            digitado = digitado.substring(0, digitado.length() - 1);
        }
    }

    private void avancar(TelaDoTelefone tela) {
        if (esperando) {
            return;
        }
        if (digitado.length() < 4) {
            erro = Component.translatable("kscash.senha.erro.formato");
            return;
        }
        senhas[passo] = digitado;
        digitado = "";
        if (passo < 2) {
            passo++;
        } else if (!senhas[1].equals(senhas[2])) {
            passo = 1;
            erro = Component.translatable("kscash.senha.erro.diferente");
        } else {
            esperando = true;
            tela.pedir(PedidoDoBanco.trocarSenha(pedido, senhas[0], senhas[1]));
        }
    }

    @Override
    public boolean esperando() {
        return esperando;
    }

    @Override
    public void resultado(TelaDoTelefone tela, ResultadoDoBanco resultado) {
        if (!resultado.pedido().equals(pedido)) {
            return;
        }
        esperando = false;
        if (resultado.ok()) {
            tela.voltarAoApp();
            tela.abrir(BancoRecibo.sucesso("kscash.banco.senha_trocada", null, List.of()));
            return;
        }
        passo = 0;
        erro = Component.translatable(resultado.erro(), resultado.tentativas());
    }
}
