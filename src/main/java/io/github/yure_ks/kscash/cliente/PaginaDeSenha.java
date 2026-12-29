package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.AppDoTelefone;
import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.EstadoDoTelefone;
import io.github.yure_ks.kscash.rede.PedidoDoTelefone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Teclado numérico para criar a senha ou entrar. Vale para os apps que pedem senha. */
final class PaginaDeSenha extends PaginaDoTelefone {
    private static final String[] TECLAS =
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "←", "0", "OK"};
    private static final int TECLA_LARGURA = 36;
    private static final int TECLA_ALTURA = 20;
    private static final int VAO = 4;
    private static final int TECLADO_Y = 58;

    private final AppDoTelefone app;
    private String digitado = "";
    /** Na criação, a senha é digitada duas vezes; aqui fica a primeira. */
    private String primeira;
    private String erro = "";

    PaginaDeSenha(AppDoTelefone app) {
        this.app = app;
    }

    @Override
    public Component titulo() {
        return app.nome();
    }

    /** O que mostrar agora: o bloqueio acaba sozinho, mesmo sem o servidor avisar. */
    private static EstadoDoTelefone.Acesso acesso(TelaDoTelefone tela) {
        EstadoDoTelefone.Acesso acesso = tela.estado().acesso();
        return acesso == EstadoDoTelefone.Acesso.BLOQUEADO && tela.segundosBloqueado() == 0
                ? EstadoDoTelefone.Acesso.PEDIR_SENHA : acesso;
    }

    private static boolean temTeclado(EstadoDoTelefone.Acesso acesso) {
        return acesso == EstadoDoTelefone.Acesso.CRIAR_SENHA
                || acesso == EstadoDoTelefone.Acesso.PEDIR_SENHA;
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        TelaDoTelefone tela = (TelaDoTelefone) telefone;
        Font fonte = Minecraft.getInstance().font;
        EstadoDoTelefone estado = tela.estado();
        EstadoDoTelefone.Acesso acesso = acesso(tela);
        int x = telefone.esquerda() + 6;
        int y = telefone.topo() + 4;
        int largura = telefone.largura() - 12;

        if (!temTeclado(acesso)) {
            int segundos = tela.segundosBloqueado();
            Component mensagem = switch (acesso) {
                case BLOQUEADO -> Component.translatable("kscash.senha.bloqueado",
                        String.format("%d:%02d", segundos / 60, segundos % 60));
                case DONO_SEM_SENHA -> Component.translatable("kscash.senha.dono_sem_senha",
                        estado.nome());
                default -> Component.translatable("kscash.senha.indisponivel");
            };
            Desenho.paragrafo(g, fonte, mensagem, x, y + 40, largura, 6, Desenho.TEXTO, true);
            return;
        }

        if (acesso == EstadoDoTelefone.Acesso.CRIAR_SENHA) {
            if (primeira == null) {
                int depois = Desenho.paragrafo(g, fonte,
                        Component.translatable("kscash.senha.crie"), x, y, largura, 2,
                        Desenho.TEXTO, true);
                Desenho.paragrafo(g, fonte, Component.translatable("kscash.senha.nao_real"), x,
                        depois, largura, 2, Desenho.APAGADO, true);
            } else {
                Desenho.paragrafo(g, fonte, Component.translatable("kscash.senha.repita"), x,
                        y + 8, largura, 2, Desenho.TEXTO, true);
            }
        } else {
            // O nome vai numa linha própria: junto de "Conta de" ele não cabe.
            Desenho.paragrafo(g, fonte, Component.translatable("kscash.tela.conta_de"), x, y,
                    largura, 1, Desenho.APAGADO, true);
            Desenho.paragrafo(g, fonte, Component.literal(estado.nome()), x, y + 10, largura, 1,
                    Desenho.TEXTO, true);
            Desenho.paragrafo(g, fonte, Component.translatable("kscash.senha.digite"), x, y + 25,
                    largura, 1, Desenho.APAGADO, true);
        }

        // Seis posições; as preenchidas ficam verdes, sem mostrar os números.
        int pontos = telefone.esquerda() + (telefone.largura() - (6 * 8 + 5 * 5)) / 2;
        for (int i = 0; i < 6; i++) {
            Desenho.cartao(g, pontos + i * 13, telefone.topo() + 46, 8, 8,
                    i < digitado.length() ? Desenho.DESTAQUE : Desenho.CARTAO_CLARO);
        }

        for (int i = 0; i < TECLAS.length; i++) {
            int tx = teclaX(telefone, i);
            int ty = teclaY(telefone, i);
            boolean sobre = mouseX >= tx && mouseX < tx + TECLA_LARGURA
                    && mouseY >= ty && mouseY < ty + TECLA_ALTURA;
            Desenho.cartao(g, tx, ty, TECLA_LARGURA, TECLA_ALTURA,
                    sobre ? Desenho.CARTAO_CLARO : Desenho.CARTAO);
            Desenho.centrado(g, fonte, Component.literal(TECLAS[i]), tx + TECLA_LARGURA / 2,
                    ty + 6, TECLAS[i].equals("OK") ? Desenho.DESTAQUE : Desenho.TEXTO);
        }

        String chave = erro.isEmpty() ? estado.erro() : erro;
        if (!chave.isEmpty()) {
            Desenho.paragrafo(g, fonte, Component.translatable(chave, estado.tentativas()), x,
                    teclaY(telefone, 9) + TECLA_ALTURA + 3, largura, 2, Desenho.ERRO, true);
        }
    }

    private static int teclaX(Telefone telefone, int indice) {
        return telefone.esquerda() + (telefone.largura() - 3 * TECLA_LARGURA - 2 * VAO) / 2
                + indice % 3 * (TECLA_LARGURA + VAO);
    }

    private static int teclaY(Telefone telefone, int indice) {
        return telefone.topo() + TECLADO_Y + indice / 3 * (TECLA_ALTURA + VAO);
    }

    @Override
    public boolean clicar(Telefone telefone, double x, double y) {
        if (!temTeclado(acesso((TelaDoTelefone) telefone))) {
            return false;
        }
        for (int i = 0; i < TECLAS.length; i++) {
            int tx = teclaX(telefone, i);
            int ty = teclaY(telefone, i);
            if (x >= tx && x < tx + TECLA_LARGURA && y >= ty && y < ty + TECLA_ALTURA) {
                switch (TECLAS[i]) {
                    case "←" -> apagar();
                    case "OK" -> confirmar((TelaDoTelefone) telefone);
                    default -> acrescentar(TECLAS[i].charAt(0));
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean digitar(Telefone telefone, char caractere) {
        if (caractere < '0' || caractere > '9'
                || !temTeclado(acesso((TelaDoTelefone) telefone))) {
            return false;
        }
        acrescentar(caractere);
        return true;
    }

    @Override
    public boolean apertar(Telefone telefone, int tecla) {
        if (!temTeclado(acesso((TelaDoTelefone) telefone))) {
            return false;
        }
        if (tecla == GLFW.GLFW_KEY_BACKSPACE) {
            apagar();
            return true;
        }
        if (tecla == GLFW.GLFW_KEY_ENTER || tecla == GLFW.GLFW_KEY_KP_ENTER) {
            confirmar((TelaDoTelefone) telefone);
            return true;
        }
        return false;
    }

    private void acrescentar(char numero) {
        if (digitado.length() < 6) {
            digitado += numero;
            erro = "";
        }
    }

    private void apagar() {
        if (!digitado.isEmpty()) {
            digitado = digitado.substring(0, digitado.length() - 1);
        }
    }

    private void confirmar(TelaDoTelefone tela) {
        if (digitado.length() < 4) {
            erro = "kscash.senha.erro.formato";
            return;
        }
        String senha = digitado;
        digitado = "";
        if (acesso(tela) != EstadoDoTelefone.Acesso.CRIAR_SENHA) {
            erro = "";
            tela.pedir(new PedidoDoTelefone(PedidoDoTelefone.Acao.ENTRAR, senha));
        } else if (primeira == null) {
            primeira = senha;
            erro = "";
        } else if (primeira.equals(senha)) {
            erro = "";
            tela.pedir(new PedidoDoTelefone(PedidoDoTelefone.Acao.CRIAR_SENHA, senha));
        } else {
            primeira = null;
            erro = "kscash.senha.erro.diferente";
        }
    }
}
