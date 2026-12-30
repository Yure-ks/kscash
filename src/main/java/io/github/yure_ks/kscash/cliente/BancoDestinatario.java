package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.rede.Destinatarios;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Locale;

/** Lista de quem pode receber, com busca pelo nome. */
final class BancoDestinatario extends PaginaDoTelefone {
    private static final int LISTA = 23;
    private static final int LINHA = 18;

    private final CampoDeTexto busca = new CampoDeTexto(16);
    private int primeira;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.banco.para_quem");
    }

    @Override
    public void aoAbrir(Telefone telefone) {
        ((TelaDoTelefone) telefone).pedir(PedidoDoBanco.destinatarios());
    }

    @Override
    public boolean usaTeclado() {
        return true;
    }

    private List<Destinatarios.Pessoa> filtradas(Telefone telefone) {
        List<Destinatarios.Pessoa> todas = ((TelaDoTelefone) telefone).pessoas();
        if (todas == null) {
            return List.of();
        }
        String procurado = busca.texto().toLowerCase(Locale.ROOT);
        return todas.stream()
                .filter(p -> p.nome().toLowerCase(Locale.ROOT).contains(procurado))
                .toList();
    }

    private static int visiveis(Telefone telefone) {
        return (telefone.altura() - LISTA) / LINHA;
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;
        busca.desenhar(g, fonte, x, y + 3, largura, 1,
                Component.translatable("kscash.banco.buscar"));

        List<Destinatarios.Pessoa> pessoas = filtradas(telefone);
        if (pessoas.isEmpty()) {
            boolean carregando = ((TelaDoTelefone) telefone).pessoas() == null;
            Desenho.paragrafo(g, fonte, Component.translatable(carregando
                            ? "kscash.banco.carregando" : "kscash.banco.ninguem"),
                    x, y + LISTA + 20, largura, 3, Desenho.APAGADO, true);
            return;
        }
        primeira = Math.max(0, Math.min(primeira, pessoas.size() - visiveis(telefone)));
        for (int i = primeira; i < pessoas.size() && i < primeira + visiveis(telefone); i++) {
            Destinatarios.Pessoa pessoa = pessoas.get(i);
            int linhaY = y + LISTA + (i - primeira) * LINHA;
            boolean sobre = Toque.dentro(mouseX, mouseY, x, linhaY, largura, LINHA - 2);
            Desenho.cartao(g, x, linhaY, largura, LINHA - 2,
                    sobre ? Desenho.CARTAO_CLARO : Desenho.CARTAO);
            g.fill(x + 5, linhaY + 6, x + 9, linhaY + 10,
                    pessoa.conectado() ? Desenho.DESTAQUE : 0xFF66666E);
            String nome = pessoa.teste()
                    ? Component.translatable("kscash.banco.de_teste", pessoa.nome()).getString()
                    : pessoa.nome();
            Desenho.linha(g, fonte, nome, x + 14, linhaY + 4, largura - 18, Desenho.TEXTO);
        }
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        List<Destinatarios.Pessoa> pessoas = filtradas(telefone);
        for (int i = primeira; i < pessoas.size() && i < primeira + visiveis(telefone); i++) {
            if (Toque.dentro(mouseX, mouseY, telefone.esquerda() + 4,
                    telefone.topo() + LISTA + (i - primeira) * LINHA, telefone.largura() - 8,
                    LINHA - 2)) {
                telefone.abrir(new BancoValor(pessoas.get(i)));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean digitar(Telefone telefone, char caractere) {
        primeira = 0;
        return busca.digitar(caractere);
    }

    @Override
    public boolean apertar(Telefone telefone, int tecla) {
        if (tecla == GLFW.GLFW_KEY_ENTER || tecla == GLFW.GLFW_KEY_KP_ENTER) {
            List<Destinatarios.Pessoa> pessoas = filtradas(telefone);
            if (pessoas.size() == 1) {
                telefone.abrir(new BancoValor(pessoas.get(0)));
            }
            return true;
        }
        return busca.apertar(tecla);
    }

    @Override
    public boolean rolar(Telefone telefone, double quanto) {
        primeira = Math.max(0, primeira - (int) Math.signum(quanto));
        return true;
    }
}
