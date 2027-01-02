package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.ResultadoDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/** A senha pedida antes de o dinheiro sair. */
final class BancoSenha extends PaginaDoTelefone implements EsperaResultado {
    private static final int TECLADO = 55;
    private static final int TECLA = 19;
    /** Erros depois dos quais dá para digitar de novo na mesma tela. */
    private static final Set<String> TENTAR_DE_NOVO = Set.of("kscash.senha.erro.errada",
            "kscash.senha.erro.aguarde", "kscash.senha.erro.formato");

    private final Component acao;
    private final Component detalhe;
    private final BiFunction<UUID, String, ?> montar;
    private final BiConsumer<TelaDoTelefone, ResultadoDoBanco> aoConcluir;
    private final String aguarde;
    /** O mesmo código em todas as tentativas: nunca paga duas vezes. */
    private final UUID pedido;
    private String digitado = "";
    private Component erro;
    private boolean esperando;
    private Component app = Component.translatable("kscash.app.ksbank");

    /** @param pagamento descreve o que será pago; repetições usam o mesmo código */
    BancoSenha(String pagamento, Component acao, Component detalhe,
               BiFunction<UUID, String, ?> montar,
               BiConsumer<TelaDoTelefone, ResultadoDoBanco> aoConcluir) {
        this(pagamento, "kscash.banco.enviando", acao, detalhe, montar, aoConcluir);
    }

    /** @param aguarde chave do texto mostrado enquanto o servidor não responde */
    BancoSenha(String pagamento, String aguarde, Component acao, Component detalhe,
               BiFunction<UUID, String, ?> montar,
               BiConsumer<TelaDoTelefone, ResultadoDoBanco> aoConcluir) {
        this.aguarde = aguarde;
        this.pedido = PedidosSemResposta.codigo(pagamento);
        this.acao = acao;
        this.detalhe = detalhe;
        this.montar = montar;
        this.aoConcluir = aoConcluir;
    }

    /** O app que pediu a senha, para o título de uma falha. */
    BancoSenha noApp(Component nome) {
        app = nome;
        return this;
    }

    @Override
    public Component titulo() {
        return Component.translatable("kscash.banco.senha");
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;
        int meio = x + largura / 2;

        Desenho.centrado(g, fonte, acao, meio, y + 3, Desenho.TEXTO);
        Desenho.paragrafo(g, fonte, detalhe, x, y + 14, largura, 1, Desenho.APAGADO, true);
        Desenho.centrado(g, fonte, Component.translatable(esperando
                ? aguarde : "kscash.banco.digite_sua_senha"), meio, y + 29,
                Desenho.TEXTO);
        Toque.pontos(g, meio, y + 42, digitado.length());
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
            case "OK" -> confirmar((TelaDoTelefone) telefone);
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
            confirmar((TelaDoTelefone) telefone);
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

    private void confirmar(TelaDoTelefone tela) {
        if (esperando) {
            return;
        }
        if (digitado.length() < 4) {
            erro = Component.translatable("kscash.senha.erro.formato");
            return;
        }
        esperando = true;
        tela.pedir(montar.apply(pedido, digitado));
        digitado = "";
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
            aoConcluir.accept(tela, resultado);
        } else if (TENTAR_DE_NOVO.contains(resultado.erro())) {
            erro = Component.translatable(resultado.erro(), resultado.tentativas());
        } else {
            tela.voltarAoApp();
            // Só a mensagem dos envios demais usa o tempo que falta.
            long espera = resultado.espera();
            tela.abrir(BancoRecibo.falha(Component.translatable(resultado.erro(),
                    String.format("%d:%02d", espera / 60, espera % 60))).noApp(app));
        }
    }
}
