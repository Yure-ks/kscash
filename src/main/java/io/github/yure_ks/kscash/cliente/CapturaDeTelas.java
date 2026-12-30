package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.KSCash;
import io.github.yure_ks.kscash.api.TipoMovimento;
import io.github.yure_ks.kscash.api.cliente.AppsDoTelefone;
import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.Destinatarios;
import io.github.yure_ks.kscash.rede.EstadoDoTelefone;
import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Ferramenta de desenvolvimento: abre o telefone com dados de exemplo, fotografa cada
 * tela e fecha o jogo. Usada pela compilação automática para conferir o desenho.
 * Não funciona no jogo normal.
 */
@Mod.EventBusSubscriber(modid = KSCash.MOD_ID, value = Dist.CLIENT)
public final class CapturaDeTelas {
    private static final boolean ATIVA =
            !FMLEnvironment.production && Boolean.getBoolean("kscash.captura");
    private static final int ESPERA = 30;

    private static int passo;
    private static int ticks;

    @SubscribeEvent
    public static void aCadaTick(TickEvent.ClientTickEvent evento) {
        Minecraft jogo = Minecraft.getInstance();
        if (!ATIVA || evento.phase != TickEvent.Phase.END || jogo.getOverlay() != null
                || jogo.screen == null) {
            return;
        }
        ticks++;
        if (passo == 0) {
            if (ticks > ESPERA) {
                proximo(jogo);
            }
        } else if (ticks == ESPERA) {
            Screenshot.grab(jogo.gameDirectory, "kscash-" + passo + ".png",
                    jogo.getMainRenderTarget(), mensagem -> { });
        } else if (ticks > ESPERA + 10) {
            proximo(jogo);
        }
    }

    private static void proximo(Minecraft jogo) {
        ticks = 0;
        passo++;
        switch (passo) {
            case 1 -> {
                mostrar(jogo, estado(EstadoDoTelefone.Acesso.PEDIR_SENHA, ""), t -> { });
                jogo.getToasts().addToast(new AvisoNaTela(avisos().get(0)));
            }
            case 2 -> {
                jogo.getToasts().clear();
                mostrar(jogo, estado(EstadoDoTelefone.Acesso.CRIAR_SENHA, ""),
                        t -> t.abrirApp(AppsDoTelefone.todos().get(0)));
            }
            case 3 -> mostrar(jogo, estado(EstadoDoTelefone.Acesso.PEDIR_SENHA,
                    "kscash.senha.erro.errada"), t -> {
                t.abrirApp(AppsDoTelefone.todos().get(0));
                t.charTyped('1', 0);
                t.charTyped('2', 0);
                t.charTyped('3', 0);
            });
            case 4 -> mostrar(jogo, estado(EstadoDoTelefone.Acesso.PEDIR_SENHA, ""),
                    t -> t.abrir(new PaginaDeAvisos()));
            case 5 -> mostrar(jogo, estado(EstadoDoTelefone.Acesso.LIBERADO, ""),
                    t -> t.abrirApp(AppsDoTelefone.todos().get(0)));
            case 6 -> mostrar(jogo, estado(EstadoDoTelefone.Acesso.BLOQUEADO, ""),
                    t -> t.abrirApp(AppsDoTelefone.todos().get(2)));
            case 7 -> banco(jogo, null);
            case 8 -> banco(jogo, new BancoDestinatario());
            case 9 -> {
                TelaDoTelefone tela = banco(jogo, new BancoValor(pessoas().get(0)));
                digitar(tela, "2500");
            }
            case 10 -> {
                TelaDoTelefone tela = banco(jogo, new BancoConfirmacao(pessoas().get(0), 2_500));
                digitar(tela, "Pizza de ontem, valeu!");
                // Numa tela onde se escreve, M e E não podem fechar o telefone.
                tela.keyPressed(GLFW.GLFW_KEY_E, 0, 0);
                tela.keyPressed(GLFW.GLFW_KEY_M, 0, 0);
                if (jogo.screen != tela) {
                    throw new IllegalStateException("M ou E fechou o telefone durante a escrita");
                }
            }
            case 11 -> {
                TelaDoTelefone tela = banco(jogo, senha());
                digitar(tela, "12");
                tela.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
            }
            case 12 -> banco(jogo, BancoRecibo.sucesso("kscash.banco.enviado", 2_500L, List.of(
                    Component.translatable("kscash.banco.para", "Amigo_Teste"),
                    Component.literal("\"Pizza de ontem, valeu!\""),
                    Component.translatable("kscash.tela.dia", 12),
                    Component.translatable("kscash.banco.codigo", "1A2B3C4D"))));
            case 13 -> banco(jogo,
                    BancoRecibo.falha("kscash.resultado.saldo_insuficiente"));
            case 14 -> banco(jogo, new BancoExtrato());
            case 15 -> banco(jogo, new BancoMovimento(conta().extrato().get(0)));
            case 16 -> banco(jogo, new BancoCobrancas());
            case 17 -> banco(jogo, new BancoCobranca(conta().cobrancas().get(0)));
            case 18 -> banco(jogo, new BancoCobranca(conta().cobrancas().get(1)));
            case 19 -> banco(jogo, new BancoRecusa(conta().cobrancas().get(0)));
            case 20 -> banco(jogo, new BancoMinhaConta());
            case 21 -> banco(jogo, new BancoTrocarSenha());
            case 22 -> enviando(jogo);
            default -> jogo.stop();
        }
    }

    private static BancoSenha senha() {
        return new BancoSenha("exemplo",
                Component.translatable("kscash.banco.enviar_valor", "K$ 25,00"),
                Component.translatable("kscash.banco.para", "Amigo_Teste"),
                (pedido, senha) -> null, (tela, resultado) -> { });
    }

    /** Com o pagamento no caminho, voltar e início não saem da tela. */
    private static void enviando(Minecraft jogo) {
        BancoSenha pagina = senha();
        TelaDoTelefone tela = banco(jogo, pagina);
        digitar(tela, "1234");
        tela.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        double barra = tela.topo() + tela.altura() + 9;
        tela.mouseClicked(tela.esquerda() + tela.largura() / 4.0, barra, 0);
        tela.mouseClicked(tela.esquerda() + tela.largura() * 3 / 4.0, barra, 0);
        if (tela.pagina() != pagina) {
            throw new IllegalStateException("Deu para sair da tela com um pagamento no caminho");
        }
        UUID codigo = PedidosSemResposta.codigo("repetido");
        if (!codigo.equals(PedidosSemResposta.codigo("repetido"))) {
            throw new IllegalStateException("O mesmo pagamento sem resposta mudou de código");
        }
        PedidosSemResposta.respondido(codigo);
        if (codigo.equals(PedidosSemResposta.codigo("repetido"))) {
            throw new IllegalStateException("Depois da resposta o código deveria ser outro");
        }
    }

    /** Abre o KSbank com dados de exemplo e, se pedida, uma das telas de dentro. */
    private static TelaDoTelefone banco(Minecraft jogo, PaginaDoTelefone pagina) {
        TelaDoTelefone tela = new TelaDoTelefone(estado(EstadoDoTelefone.Acesso.LIBERADO, ""),
                pedido -> { });
        jogo.setScreen(tela);
        tela.abrirApp(AppsDoTelefone.todos().get(0));
        tela.receber(conta());
        tela.receber(new Destinatarios(pessoas()));
        if (pagina != null) {
            tela.abrir(pagina);
        }
        return tela;
    }

    private static void digitar(TelaDoTelefone tela, String texto) {
        for (char caractere : texto.toCharArray()) {
            tela.charTyped(caractere, 0);
        }
    }

    private static List<Destinatarios.Pessoa> pessoas() {
        return List.of(
                new Destinatarios.Pessoa(new UUID(0, 2), "Amigo_Teste", true, false),
                new Destinatarios.Pessoa(new UUID(0, 3), "Vizinha", true, false),
                new Destinatarios.Pessoa(new UUID(0, 4), "Ana", false, false),
                new Destinatarios.Pessoa(new UUID(0, 5), "Nome_Bem_Comprido", false, false),
                new Destinatarios.Pessoa(new UUID(0, 6), "Carlos", false, true),
                new Destinatarios.Pessoa(new UUID(0, 7), "Diego", false, false),
                new Destinatarios.Pessoa(new UUID(0, 8), "Elisa", false, false),
                new Destinatarios.Pessoa(new UUID(0, 9), "Fabio", false, false),
                new Destinatarios.Pessoa(new UUID(0, 10), "Gabi", false, false));
    }

    private static ContaDoBanco conta() {
        return new ContaDoBanco("Jogador_Exemplo", "7F3A91C2", 123_456, List.of(
                new ContaDoBanco.Linha(TipoMovimento.TRANSFERENCIA, 288_000, -2_500,
                        "Amigo_Teste", "Pizza de ontem, valeu!", "1A2B3C4D"),
                new ContaDoBanco.Linha(TipoMovimento.TRANSFERENCIA, 264_000, 15_000,
                        "Nome_Bem_Comprido", "Transferência", "22222222"),
                new ContaDoBanco.Linha(TipoMovimento.COBRANCA, 240_000, -4_990, "",
                        "Compra na loja de ferramentas", "33333333"),
                new ContaDoBanco.Linha(TipoMovimento.CREDITO, 216_000, 8_000, "",
                        "Salário da semana", "44444444"),
                new ContaDoBanco.Linha(TipoMovimento.AJUSTE_ADMINISTRATIVO, 192_000, 5_000, "",
                        "Ajuste do administrador", "55555555"),
                new ContaDoBanco.Linha(TipoMovimento.SALDO_INICIAL, 0, 10_000, "",
                        "Saldo inicial", "66666666")),
                List.of(
                        new ContaDoBanco.Pendente(new UUID(1, 1), 4_500,
                                "Aluguel da garagem na praça central", "KScash Imóveis",
                                "Vizinha", 19),
                        new ContaDoBanco.Pendente(new UUID(1, 2), 250_000, "Carro novo",
                                "KScash", "", 17)));
    }

    private static void mostrar(Minecraft jogo, EstadoDoTelefone estado,
                                Consumer<TelaDoTelefone> preparar) {
        TelaDoTelefone tela = new TelaDoTelefone(estado, pedido -> { });
        jogo.setScreen(tela);
        preparar.accept(tela);
    }

    private static EstadoDoTelefone estado(EstadoDoTelefone.Acesso acesso, String erro) {
        return new EstadoDoTelefone(new UUID(0, 1), "Jogador_Exemplo", true, acesso,
                acesso == EstadoDoTelefone.Acesso.BLOQUEADO ? 598 : 0, 2, erro, avisos(), 3);
    }

    private static List<CaixaDeAvisos.Aviso> avisos() {
        return List.of(
                new CaixaDeAvisos.Aviso(72_000, "recebeu", 123_456, "Amigo_Teste", ""),
                new CaixaDeAvisos.Aviso(48_000, "admin_mais", 5_000, "", ""),
                new CaixaDeAvisos.Aviso(24_000, "pagamento", 2_500, "",
                        "Compra na loja de ferramentas"),
                new CaixaDeAvisos.Aviso(0, "boas_vindas", 10_000, "", ""));
    }

    private CapturaDeTelas() {
    }
}
