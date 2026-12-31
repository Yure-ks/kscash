package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.nucleo.Cedulas;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import io.github.yure_ks.kscash.rede.ResultadoDoBanco;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Depositar tudo, ou escolher quantas notas de cada valor. Não pede a senha de novo. */
final class CaixaDeposito extends PaginaDoTelefone implements EsperaResultado {
    private static final int LINHA = 24;
    private static final int DEPOSITAR = 102;
    private static final int TUDO = 128;
    private static final int MENOS = 70;
    private static final int MAIS = 110;

    private final int[] escolhidas = new int[Cedulas.VALORES.size()];
    /** O código do pedido no caminho, ou null. */
    private UUID pedido;
    private Component erro;

    @Override
    public Component titulo() {
        return Component.translatable("kscash.caixa.depositar");
    }

    private static int[] notas(Telefone telefone) {
        return ((TelaDoCaixa) telefone).notas();
    }

    private long total() {
        long reais = 0;
        for (int i = 0; i < escolhidas.length; i++) {
            reais += (long) escolhidas[i] * Cedulas.VALORES.get(i);
        }
        return reais * 100;
    }

    @Override
    public void desenhar(GuiGraphics g, Telefone telefone, int mouseX, int mouseY) {
        Font fonte = Minecraft.getInstance().font;
        int[] tem = notas(telefone);
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;
        int meio = x + largura / 2;

        boolean nenhuma = true;
        for (int i = 0; i < tem.length; i++) {
            nenhuma &= tem[i] == 0;
            // O inventário pode ter mudado desde a escolha.
            escolhidas[i] = Math.min(escolhidas[i], tem[i]);
            int linhaY = y + 3 + i * LINHA;
            Desenho.cartao(g, x, linhaY, largura, LINHA - 2, Desenho.CARTAO);
            Desenho.texto(g, fonte, Component.literal("K$ " + Cedulas.VALORES.get(i)), x + 5,
                    linhaY + 3, Desenho.TEXTO);
            Desenho.texto(g, fonte, Component.translatable("kscash.caixa.tem", tem[i]), x + 5,
                    linhaY + 13, Desenho.APAGADO);
            Toque.botao(g, fonte, Component.literal("-"), x + MENOS, linhaY + 3, 18, 16, mouseX,
                    mouseY, escolhidas[i] > 0 ? Desenho.TEXTO : 0xFF66666E);
            Desenho.centrado(g, fonte, Component.literal(Integer.toString(escolhidas[i])),
                    x + (MENOS + 18 + MAIS) / 2, linhaY + 7, Desenho.TEXTO);
            Toque.botao(g, fonte, Component.literal("+"), x + MAIS, linhaY + 3, 18, 16, mouseX,
                    mouseY, escolhidas[i] < tem[i] ? Desenho.TEXTO : 0xFF66666E);
        }
        Component principal = pedido != null
                ? Component.translatable("kscash.caixa.depositando")
                : total() == 0 ? Component.translatable("kscash.caixa.escolha")
                : Component.translatable("kscash.caixa.depositar_valor",
                TextosDoBanco.dinheiro(total()));
        if (total() > 0 && pedido == null) {
            Toque.principal(g, fonte, principal, x, y + DEPOSITAR, largura, 22, mouseX, mouseY);
        } else {
            Desenho.cartao(g, x, y + DEPOSITAR, largura, 22, Desenho.CARTAO);
            Desenho.centrado(g, fonte, principal, meio, y + DEPOSITAR + 7, Desenho.APAGADO);
        }
        Toque.botao(g, fonte, Component.translatable("kscash.caixa.depositar_tudo"), x, y + TUDO,
                largura, 20, mouseX, mouseY, nenhuma ? 0xFF66666E : Desenho.DESTAQUE);
        Component aviso = erro != null ? erro
                : nenhuma ? Component.translatable("kscash.caixa.sem_notas") : null;
        if (aviso != null) {
            Desenho.paragrafo(g, fonte, aviso, x, y + TUDO + 25, largura, 2,
                    erro != null ? Desenho.ERRO : Desenho.APAGADO, true);
        }
    }

    @Override
    public boolean clicar(Telefone telefone, double mouseX, double mouseY) {
        if (pedido != null) {
            return false;
        }
        int[] tem = notas(telefone);
        int x = telefone.esquerda() + 4;
        int y = telefone.topo();
        int largura = telefone.largura() - 8;
        for (int i = 0; i < tem.length; i++) {
            int linhaY = y + 3 + i * LINHA;
            if (Toque.dentro(mouseX, mouseY, x + MENOS, linhaY + 3, 18, 16)) {
                escolhidas[i] = Math.max(0, escolhidas[i] - 1);
                erro = null;
                return true;
            }
            if (Toque.dentro(mouseX, mouseY, x + MAIS, linhaY + 3, 18, 16)) {
                escolhidas[i] = Math.min(tem[i], escolhidas[i] + 1);
                erro = null;
                return true;
            }
        }
        if (Toque.dentro(mouseX, mouseY, x, y + DEPOSITAR, largura, 22) && total() > 0) {
            List<Integer> quantas = new ArrayList<>();
            for (int escolhida : escolhidas) {
                quantas.add(escolhida);
            }
            enviar((TelaDoTelefone) telefone, quantas);
            return true;
        }
        if (Toque.dentro(mouseX, mouseY, x, y + TUDO, largura, 20)) {
            // "Tudo" é tudo o que o servidor achar, mesmo que a tela esteja atrasada.
            enviar((TelaDoTelefone) telefone,
                    Collections.nCopies(Cedulas.VALORES.size(), Integer.MAX_VALUE));
            return true;
        }
        return false;
    }

    private void enviar(TelaDoTelefone tela, List<Integer> quantas) {
        erro = null;
        pedido = UUID.randomUUID();
        tela.pedir(PedidoDoBanco.depositar(pedido, quantas));
    }

    @Override
    public boolean esperando() {
        return pedido != null;
    }

    @Override
    public void resultado(TelaDoTelefone tela, ResultadoDoBanco resultado) {
        if (!resultado.pedido().equals(pedido)) {
            return;
        }
        pedido = null;
        if (!resultado.ok()) {
            erro = Component.translatable(resultado.erro());
            return;
        }
        List<Component> linhas = new ArrayList<>();
        if (resultado.recusadas() > 0) {
            linhas.add(Component.translatable("kscash.caixa.recusadas", resultado.recusadas()));
        }
        linhas.add(TextosDoBanco.dia(resultado.tick()));
        linhas.add(Component.translatable("kscash.banco.codigo", resultado.codigo()));
        tela.voltarAoApp();
        tela.abrir(BancoRecibo.sucesso("kscash.caixa.depositado", resultado.valor(), linhas));
    }
}
