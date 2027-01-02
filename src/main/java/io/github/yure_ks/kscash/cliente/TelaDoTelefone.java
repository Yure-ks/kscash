package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.api.cliente.AppDoTelefone;
import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.api.cliente.Telefone;
import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import io.github.yure_ks.kscash.nucleo.Mercado;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.Destinatarios;
import io.github.yure_ks.kscash.rede.EstadoDoTelefone;
import io.github.yure_ks.kscash.rede.PainelDaBolsa;
import io.github.yure_ks.kscash.rede.PedidoDaBolsa;
import io.github.yure_ks.kscash.rede.PedidoDoTelefone;
import io.github.yure_ks.kscash.rede.ResultadoDoBanco;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/**
 * O aparelho: moldura, barra de cima, botões de baixo e a tela do app no meio. O caixa
 * eletrônico é o mesmo aparelho com outra moldura.
 */
class TelaDoTelefone extends Screen implements Telefone {
    static final int LARGURA = 146;
    static final int ALTURA = 230;
    static final int BORDA = 4;
    private static final int BARRA = 12;
    static final int NAVEGACAO = 18;
    private static final int TITULO = 16;

    /** Uma tela aberta e o app a que pertence (null na tela inicial). */
    private record Aberta(PaginaDoTelefone pagina, AppDoTelefone app) {
    }

    private final Consumer<Object> envio;
    private final Deque<Aberta> pilha = new ArrayDeque<>();
    private EstadoDoTelefone estado;
    private long recebidoEm;
    private ContaDoBanco banco;
    private List<Destinatarios.Pessoa> pessoas;
    private Mercado.Painel bolsa;
    private long bolsaPedidaEm;

    TelaDoTelefone(EstadoDoTelefone estado, Consumer<Object> envio) {
        this(Component.literal("Ks phone"), estado, envio);
        empilhar(new PaginaInicial(), null);
    }

    /** Sem tela nenhuma: quem estende abre a primeira. */
    TelaDoTelefone(Component nome, EstadoDoTelefone estado, Consumer<Object> envio) {
        super(nome);
        this.envio = envio;
        this.estado = estado;
        this.recebidoEm = Util.getMillis();
    }

    EstadoDoTelefone estado() {
        return estado;
    }

    /** Segundos que faltam do bloqueio, contados a partir do que o servidor informou. */
    int segundosBloqueado() {
        long passados = (Util.getMillis() - recebidoEm) / 1000;
        return (int) Math.max(0, estado.segundosBloqueado() - passados);
    }

    void pedir(Object pedido) {
        envio.accept(pedido);
    }

    // ----- KSbank -----

    /** Saldo e extrato recebidos do servidor, ou null se ainda não chegaram. */
    ContaDoBanco banco() {
        return banco;
    }

    /** Quem pode receber dinheiro, ou null se a lista ainda não chegou. */
    List<Destinatarios.Pessoa> pessoas() {
        return pessoas;
    }

    // ----- KS Bolsa -----

    /** Preços e carteira recebidos do servidor, ou null se ainda não chegaram. */
    Mercado.Painel bolsa() {
        return bolsa;
    }

    /** Pede os preços de novo se já faz alguns segundos; as telas da bolsa chamam sempre. */
    void acompanharBolsa() {
        if (Util.getMillis() - bolsaPedidaEm >= 3_000) {
            pedirBolsa();
        }
    }

    void pedirBolsa() {
        bolsaPedidaEm = Util.getMillis();
        pedir(PedidoDaBolsa.atualizar());
    }

    void receber(PainelDaBolsa dados) {
        bolsa = dados.painel();
    }

    void receber(ContaDoBanco conta) {
        banco = conta;
    }

    void receber(Destinatarios lista) {
        pessoas = lista.pessoas();
    }

    void receber(ResultadoDoBanco resultado) {
        if (pagina() instanceof EsperaResultado espera) {
            espera.resultado(this, resultado);
        }
    }

    /** Volta à primeira tela do app aberto, esquecendo o caminho até aqui. */
    void voltarAoApp() {
        while (pilha.size() > paginasAteOApp()) {
            pilha.pop();
        }
    }

    /** No telefone, a tela inicial e a primeira tela do app. */
    int paginasAteOApp() {
        return 2;
    }

    /** Depois de um bloqueio ou de uma senha apagada, mostra o motivo na tela de senha. */
    void perderAcesso(AppDoTelefone app) {
        banco = null;
        bolsa = null;
        inicio();
        abrirApp(app);
    }

    /** Esquece tudo e começa de novo por este app. */
    void recomecar(AppDoTelefone app) {
        pilha.clear();
        banco = null;
        bolsa = null;
        abrirApp(app);
    }

    void atualizar(EstadoDoTelefone novo) {
        estado = novo;
        recebidoEm = Util.getMillis();
        Aberta atual = pilha.peek();
        if (atual == null || atual.app() == null || !atual.app().exigeSenha()) {
            return;
        }
        boolean naSenha = atual.pagina() instanceof PaginaDeSenha;
        if (naSenha && novo.acesso() == EstadoDoTelefone.Acesso.LIBERADO) {
            pilha.pop();
            empilhar(atual.app().pagina().get(), atual.app());
        } else if (!naSenha && novo.acesso() != EstadoDoTelefone.Acesso.LIBERADO) {
            perderAcesso(atual.app());
        }
    }

    void novoAviso(CaixaDeAvisos.Aviso aviso) {
        if (!estado.ehDono()) {
            return;
        }
        List<CaixaDeAvisos.Aviso> avisos = new ArrayList<>();
        avisos.add(aviso);
        avisos.addAll(estado.avisos());
        comAvisos(avisos.subList(0, Math.min(avisos.size(), CaixaDeAvisos.MAXIMO)),
                estado.naoLidos() + 1);
    }

    void avisosLidos() {
        comAvisos(estado.avisos(), 0);
    }

    private void comAvisos(List<CaixaDeAvisos.Aviso> avisos, int naoLidos) {
        estado = new EstadoDoTelefone(estado.conta(), estado.nome(), estado.ehDono(),
                estado.acesso(), estado.segundosBloqueado(), estado.tentativas(), estado.erro(),
                List.copyOf(avisos), naoLidos);
    }

    /** Abre um app; se ele pede senha e ainda não foi digitada, passa antes pela senha. */
    void abrirApp(AppDoTelefone app) {
        boolean precisa = app.exigeSenha() && estado.acesso() != EstadoDoTelefone.Acesso.LIBERADO;
        empilhar(precisa ? new PaginaDeSenha(app) : app.pagina().get(), app);
    }

    private void empilhar(PaginaDoTelefone pagina, AppDoTelefone app) {
        pilha.push(new Aberta(pagina, app));
        pagina.aoAbrir(this);
    }

    PaginaDoTelefone pagina() {
        return pilha.element().pagina();
    }

    // ----- Telefone -----

    /** A largura do aparelho inteiro: de pé ou deitado, conforme a tela aberta. */
    int larguraDoAparelho() {
        return pagina().deitado() ? ALTURA : LARGURA;
    }

    int alturaDoAparelho() {
        return pagina().deitado() ? LARGURA : ALTURA;
    }

    int aparelhoX() {
        return (width - larguraDoAparelho()) / 2;
    }

    int aparelhoY() {
        return (height - alturaDoAparelho()) / 2;
    }

    @Override
    public int esquerda() {
        return aparelhoX() + BORDA;
    }

    @Override
    public int topo() {
        return aparelhoY() + BORDA + BARRA + (pagina().titulo() == null ? 0 : TITULO);
    }

    @Override
    public int largura() {
        return larguraDoAparelho() - 2 * BORDA;
    }

    @Override
    public int altura() {
        return alturaDoAparelho() - 2 * BORDA - BARRA - NAVEGACAO
                - (pagina().titulo() == null ? 0 : TITULO);
    }

    @Override
    public void abrir(PaginaDoTelefone pagina) {
        empilhar(pagina, pilha.element().app());
    }

    @Override
    public void voltar() {
        if (pilha.size() > 1) {
            pilha.pop();
        } else {
            onClose();
        }
    }

    @Override
    public void inicio() {
        while (pilha.size() > 1) {
            pilha.pop();
        }
    }

    @Override
    public String nomeDaConta() {
        return estado.nome();
    }

    @Override
    public boolean ehDono() {
        return estado.ehDono();
    }

    // ----- Tela do Minecraft -----

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float parcial) {
        renderBackground(g);
        int x = aparelhoX();
        int y = aparelhoY();
        desenharAparelho(g, x, y);
        desenharBarra(g, x + BORDA, y + BORDA);

        Component titulo = pagina().titulo();
        if (titulo != null) {
            Desenho.centrado(g, font, titulo, x + larguraDoAparelho() / 2, y + BORDA + BARRA + 3,
                    Desenho.DESTAQUE);
        }
        g.enableScissor(esquerda(), topo(), esquerda() + largura(), topo() + altura());
        pagina().desenhar(g, this, mouseX, mouseY);
        g.disableScissor();

        desenharNavegacao(g);
    }

    void desenharAparelho(GuiGraphics g, int x, int y) {
        Desenho.cartao(g, x, y, larguraDoAparelho(), alturaDoAparelho(), Desenho.APARELHO);
        Desenho.cartao(g, x + BORDA, y + BORDA, largura(), alturaDoAparelho() - 2 * BORDA,
                Desenho.TELA);
    }

    private void desenharBarra(GuiGraphics g, int x, int y) {
        long dia = 3;
        long hora = 8;
        long minuto = 30;
        if (minecraft != null && minecraft.level != null) {
            // O dia é o mesmo do extrato; o relógio é o do céu (6h = amanhecer).
            dia = minecraft.level.getGameTime() / 24_000;
            long doDia = Math.floorMod(minecraft.level.getDayTime(), 24_000L);
            hora = (doDia / 1000 + 6) % 24;
            minuto = doDia % 1000 * 60 / 1000;
        }
        Desenho.texto(g, font, Component.translatable("kscash.tela.dia", dia), x + 5, y + 3,
                Desenho.APAGADO);
        Component relogio = Component.literal(String.format("%02d:%02d", hora, minuto));
        Desenho.texto(g, font, relogio, x + largura() - 5 - font.width(relogio), y + 3,
                Desenho.APAGADO);
    }

    int navegacaoY() {
        return aparelhoY() + alturaDoAparelho() - BORDA - NAVEGACAO;
    }

    void desenharNavegacao(GuiGraphics g) {
        int meio = navegacaoY() + NAVEGACAO / 2;
        // Seta de voltar.
        int seta = esquerda() + largura() / 4;
        for (int i = 0; i < 5; i++) {
            g.fill(seta - 3 + i, meio - i, seta - 2 + i, meio - i + 1, Desenho.APAGADO);
            g.fill(seta - 3 + i, meio + i, seta - 2 + i, meio + i + 1, Desenho.APAGADO);
        }
        // Botão de início.
        int casa = esquerda() + largura() * 3 / 4;
        g.fill(casa - 2, meio - 4, casa + 3, meio - 3, Desenho.APAGADO);
        g.fill(casa - 2, meio + 4, casa + 3, meio + 5, Desenho.APAGADO);
        g.fill(casa - 4, meio - 2, casa - 3, meio + 3, Desenho.APAGADO);
        g.fill(casa + 4, meio - 2, casa + 5, meio + 3, Desenho.APAGADO);
        g.fill(casa - 3, meio - 3, casa - 2, meio - 2, Desenho.APAGADO);
        g.fill(casa + 3, meio - 3, casa + 4, meio - 2, Desenho.APAGADO);
        g.fill(casa - 3, meio + 3, casa - 2, meio + 4, Desenho.APAGADO);
        g.fill(casa + 3, meio + 3, casa + 4, meio + 4, Desenho.APAGADO);
    }

    /** O botão de baixo à direita: no telefone, a tela inicial. */
    void botaoDaDireita() {
        inicio();
    }

    void som() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int botao) {
        if (botao != 0) {
            return super.mouseClicked(x, y, botao);
        }
        if (x >= esquerda() && x < esquerda() + largura()) {
            if (y >= navegacaoY() && y < navegacaoY() + NAVEGACAO) {
                // Esperando a resposta de um pagamento, não dá para voltar e mandar de novo.
                if (pagina() instanceof EsperaResultado espera && espera.esperando()) {
                    return true;
                }
                som();
                if (x < esquerda() + largura() / 2.0) {
                    voltar();
                } else {
                    botaoDaDireita();
                }
                return true;
            }
            if (y >= topo() && y < topo() + altura() && pagina().clicar(this, x, y)) {
                som();
                return true;
            }
        }
        return super.mouseClicked(x, y, botao);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double quanto) {
        return pagina().rolar(this, quanto) || super.mouseScrolled(x, y, quanto);
    }

    @Override
    public boolean keyPressed(int tecla, int codigo, int modificadores) {
        if (pagina().apertar(this, tecla)) {
            return true;
        }
        // Numa tela onde se escreve, M e E são letras e não fecham o telefone.
        if (minecraft != null && !pagina().usaTeclado()
                && (ClienteKSCash.TECLA.matches(tecla, codigo)
                || minecraft.options.keyInventory.matches(tecla, codigo))) {
            onClose();
            return true;
        }
        return super.keyPressed(tecla, codigo, modificadores);
    }

    @Override
    public boolean charTyped(char caractere, int modificadores) {
        return pagina().digitar(this, caractere) || super.charTyped(caractere, modificadores);
    }

    @Override
    public void onClose() {
        pedir(new PedidoDoTelefone(PedidoDoTelefone.Acao.FECHAR));
        super.onClose();
    }

    /** O jogo não pausa: a conversa com o servidor precisa continuar. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
