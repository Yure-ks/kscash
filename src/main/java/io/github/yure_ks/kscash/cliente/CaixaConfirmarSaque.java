package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.nucleo.Cedulas;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** "Você vai sacar ...": mostra as notas que vão sair antes de pedir a senha. */
final class CaixaConfirmarSaque extends PaginaDoTelefone {
    private static final int CONFIRMAR = 112;
    private static final int CANCELAR = 140;

    private final long valor;
    private final int[] notas;

    CaixaConfirmarSaque(long valor) {
        this.valor = valor;
        this.notas = Cedulas.distribuir(valor / 100);
    }

    @Override
    public Component titulo() {
        return Component.translatable("kscash.caixa.confirmar_saque");
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        ContaDoBanco conta = ((TelaDoTelefone) telefone).banco();
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;
        int meio = x + largura / 2;

        Desenho.centrado(g, fonte, Component.translatable("kscash.caixa.vai_sacar"), meio, y + 5,
                Desenho.APAGADO);
        Desenho.grande(g, fonte, TextosDoBanco.dinheiro(valor), meio, y + 18, largura,
                Desenho.DESTAQUE);
        int linhaY = y + 39;
        for (int i = 0; i < notas.length; i++) {
            if (notas[i] > 0) {
                Desenho.centrado(g, fonte, Component.translatable("kscash.caixa.notas_de",
                        notas[i], Cedulas.VALORES.get(i)), meio, linhaY, Desenho.TEXTO);
                linhaY += Desenho.ALTURA_DA_LINHA + 1;
            }
        }
        if (conta != null) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.banco.saldo_depois",
                    TextosDoBanco.dinheiro(conta.saldo() - valor)), meio, y + 90, Desenho.APAGADO);
        }
        Toque.principal(g, fonte, Component.translatable("kscash.banco.confirmar"), x,
                y + CONFIRMAR, largura, 22, mouseX, mouseY);
        Toque.botao(g, fonte, Component.translatable("kscash.banco.cancelar"), x, y + CANCELAR,
                largura, 20, mouseX, mouseY, Desenho.APAGADO);
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        int x = telefone.esquerda() + 4;
        int largura = telefone.largura() - 8;
        if (Toque.dentro(mouseX, mouseY, x, telefone.topo() + CONFIRMAR, largura, 22)) {
            pedirSenha(telefone);
            return true;
        }
        if (Toque.dentro(mouseX, mouseY, x, telefone.topo() + CANCELAR, largura, 20)) {
            ((TelaDoTelefone) telefone).voltarAoApp();
            return true;
        }
        return false;
    }

    @Override
    public boolean apertar(Telefone telefone, int tecla) {
        if (tecla == GLFW.GLFW_KEY_ENTER || tecla == GLFW.GLFW_KEY_KP_ENTER) {
            pedirSenha(telefone);
            return true;
        }
        return false;
    }

    private void pedirSenha(Telefone telefone) {
        int total = Arrays.stream(notas).sum();
        telefone.abrir(new BancoSenha("sacar:" + valor, "kscash.caixa.sacando",
                Component.translatable("kscash.caixa.sacar_valor", TextosDoBanco.dinheiro(valor)),
                Component.translatable(total == 1
                        ? "kscash.caixa.em_uma_nota" : "kscash.caixa.em_notas", total),
                (pedido, senha) -> PedidoDoBanco.sacar(pedido, valor, senha),
                (tela, resultado) -> {
                    List<Component> linhas = new ArrayList<>();
                    linhas.add(Component.translatable("kscash.caixa.pegue"));
                    linhas.add(Component.literal(TextosDoBanco.notas(notas)));
                    linhas.add(TextosDoBanco.dia(resultado.tick()));
                    linhas.add(Component.translatable("kscash.banco.codigo", resultado.codigo()));
                    tela.voltarAoApp();
                    tela.abrir(BancoRecibo.sucesso("kscash.caixa.sacado", valor, linhas));
                }));
    }
}
