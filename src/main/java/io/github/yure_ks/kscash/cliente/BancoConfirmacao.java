package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.Destinatarios;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** "Você vai enviar ... para ...": confere antes de pedir a senha. */
final class BancoConfirmacao extends PaginaDoTelefone {
    private static final int CAMPO = 87;
    private static final int CONFIRMAR = 118;
    private static final int CANCELAR = 146;

    private final Destinatarios.Pessoa destino;
    private final long valor;
    private final CampoDeTexto mensagem = new CampoDeTexto(PedidoDoBanco.TAMANHO_DA_MENSAGEM);

    BancoConfirmacao(Destinatarios.Pessoa destino, long valor) {
        this.destino = destino;
        this.valor = valor;
    }

    @Override
    public Component titulo() {
        return Component.translatable("kscash.banco.confirmar_envio");
    }

    @Override
    public boolean usaTeclado() {
        return true;
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        ContaDoBanco conta = ((TelaDoTelefone) telefone).banco();
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;
        int meio = x + largura / 2;

        Desenho.centrado(g, fonte, Component.translatable("kscash.banco.vai_enviar"), meio, y + 4,
                Desenho.APAGADO);
        Desenho.grande(g, fonte, TextosDoBanco.dinheiro(valor), meio, y + 16, largura,
                Desenho.DESTAQUE);
        Desenho.centrado(g, fonte, Component.translatable("kscash.banco.para_minusculo"), meio,
                y + 34, Desenho.APAGADO);
        Desenho.centrado(g, fonte, Component.literal(destino.nome()), meio, y + 45, Desenho.TEXTO);
        if (conta != null) {
            Desenho.centrado(g, fonte, Component.translatable("kscash.banco.saldo_depois",
                    TextosDoBanco.dinheiro(conta.saldo() - valor)), meio, y + 60, Desenho.APAGADO);
        }
        Desenho.texto(g, fonte, Component.translatable("kscash.banco.mensagem"), x, y + 76,
                Desenho.APAGADO);
        mensagem.desenhar(g, fonte, x, y + CAMPO, largura, 2,
                Component.translatable("kscash.banco.escreva"));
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
    public boolean digitar(Telefone telefone, char caractere) {
        return mensagem.digitar(caractere);
    }

    @Override
    public boolean apertar(Telefone telefone, int tecla) {
        if (tecla == GLFW.GLFW_KEY_ENTER || tecla == GLFW.GLFW_KEY_KP_ENTER) {
            pedirSenha(telefone);
            return true;
        }
        return mensagem.apertar(tecla);
    }

    private void pedirSenha(Telefone telefone) {
        String texto = mensagem.texto().strip();
        telefone.abrir(new BancoSenha(
                "enviar:" + destino.conta() + ":" + valor + ":" + texto,
                Component.translatable("kscash.banco.enviar_valor", TextosDoBanco.dinheiro(valor)),
                Component.translatable("kscash.banco.para", destino.nome()),
                (pedido, senha) -> PedidoDoBanco.transferir(pedido, destino.conta(), valor, texto,
                        senha),
                (tela, resultado) -> {
                    List<Component> linhas = new ArrayList<>();
                    linhas.add(Component.translatable("kscash.banco.para", destino.nome()));
                    if (!texto.isEmpty()) {
                        linhas.add(Component.literal("\"" + texto + "\""));
                    }
                    linhas.add(TextosDoBanco.dia(resultado.tick()));
                    linhas.add(Component.translatable("kscash.banco.codigo", resultado.codigo()));
                    tela.voltarAoApp();
                    tela.abrir(BancoRecibo.sucesso("kscash.banco.enviado", valor, linhas));
                }));
    }
}
