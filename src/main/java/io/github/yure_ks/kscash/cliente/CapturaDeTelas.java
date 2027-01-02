package io.github.yure_ks.kscash.cliente;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.yure_ks.kscash.KSCash;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.TipoMovimento;
import io.github.yure_ks.kscash.api.cliente.AppsDoTelefone;
import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import io.github.yure_ks.kscash.conteudo.CaixaEletronicoBlock;
import io.github.yure_ks.kscash.conteudo.KSCashBlocos;
import io.github.yure_ks.kscash.conteudo.KSCashItens;
import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import io.github.yure_ks.kscash.nucleo.Cedulas;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.Mercado;
import io.github.yure_ks.kscash.nucleo.RegrasBolsa;
import io.github.yure_ks.kscash.nucleo.RegrasEconomia;
import io.github.yure_ks.kscash.nucleo.Vigia;
import io.github.yure_ks.kscash.rede.ContaDoBanco;
import io.github.yure_ks.kscash.rede.Destinatarios;
import io.github.yure_ks.kscash.rede.EstadoDoTelefone;
import io.github.yure_ks.kscash.rede.PainelDaBolsa;
import io.github.yure_ks.kscash.rede.PedidoDaBolsa;
import io.github.yure_ks.kscash.rede.PedidoDoBanco;
import io.github.yure_ks.kscash.rede.PedidoDoCaixa;
import io.github.yure_ks.kscash.rede.ResultadoDoBanco;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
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
            case 15 -> banco(jogo, new BancoMovimento(conta().extrato().get(1)));
            case 16 -> banco(jogo, new BancoCobrancas());
            case 17 -> banco(jogo, new BancoCobranca(conta().cobrancas().get(0)));
            case 18 -> banco(jogo, new BancoCobranca(conta().cobrancas().get(1)));
            case 19 -> banco(jogo, new BancoRecusa(conta().cobrancas().get(0)));
            case 20 -> banco(jogo, new BancoMinhaConta());
            case 21 -> banco(jogo, new BancoTrocarSenha());
            case 22 -> enviando(jogo);
            case 23 -> caixaComSenha(jogo);
            case 24 -> caixa(jogo, null);
            case 25 -> caixa(jogo, new CaixaSaque());
            case 26 -> digitar(caixa(jogo, new CaixaOutroValor()), "135");
            // O maior número de linhas: uma nota de cada valor.
            case 27 -> caixa(jogo, new CaixaConfirmarSaque(17_100));
            case 28 -> sacando(jogo);
            case 29 -> caixa(jogo, BancoRecibo.sucesso("kscash.caixa.sacado", 17_100L, List.of(
                    Component.translatable("kscash.caixa.pegue"),
                    Component.literal(TextosDoBanco.notas(Cedulas.distribuir(171))),
                    Component.translatable("kscash.tela.dia", 12),
                    Component.translatable("kscash.banco.codigo", "1A2B3C4D"))));
            case 30 -> deposito(jogo);
            case 31 -> caixa(jogo, BancoRecibo.sucesso("kscash.caixa.depositado", 37_000L, List.of(
                    Component.translatable("kscash.caixa.recusadas", 13),
                    Component.translatable("kscash.tela.dia", 12),
                    Component.translatable("kscash.banco.codigo", "1A2B3C4D"))));
            case 32 -> caixa(jogo, BancoRecibo.falha(Component.translatable(
                    "kscash.banco.erro.muitos_envios", "1:59")));
            case 33 -> caixa(jogo, new BancoExtrato());
            case 34 -> jogo.setScreen(new Vitrine());
            case 35 -> jogo.setScreen(new TelaDoCartao(new UUID(0, 1), "Jogador_Exemplo",
                    "9057384012765091"));
            case 36 -> segundaVia(jogo);
            case 37 -> caixa(jogo, BancoRecibo.sucesso("kscash.caixa.segunda_via_feita", null,
                    List.of(Component.translatable("kscash.caixa.segunda_via_pegue"))));
            case 38 -> bolsa(jogo, null);
            case 39 -> bolsa(jogo, new BolsaEmpresa("RFND"));
            case 40 -> graficoDeitado(jogo);
            case 41 -> digitar(bolsa(jogo, new BolsaQuantidade("FSRS", true)), "3");
            case 42 -> bolsa(jogo, new BolsaConfirmacao("FSRS", true, 3));
            case 43 -> ordemDeCompra(jogo, false);
            case 44 -> ordemDeCompra(jogo, true);
            case 45 -> bolsa(jogo, new BolsaCarteira());
            case 46 -> bolsa(jogo, new BolsaHistorico());
            case 47 -> bolsa(jogo, new BolsaNoticias());
            case 48 -> {
                // Mais do que o saldo paga: o aviso aparece e a tela não avança.
                TelaDoTelefone tela = bolsa(jogo, new BolsaQuantidade("RFND", true));
                digitar(tela, "999");
                tela.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
                exigir(tela.pagina() instanceof BolsaQuantidade,
                        "Deu para seguir sem saldo");
            }
            default -> jogo.stop();
        }
    }

    private static Mercado.Painel painelDeExemplo;

    /**
     * Uma bolsa de verdade, com alguns dias de preços e negócios, passada pela mesma
     * codificação da rede.
     */
    private static Mercado.Painel painelDeExemplo() {
        if (painelDeExemplo != null) {
            return painelDeExemplo;
        }
        long[] tick = {0};
        Economia economia = new Economia(RegrasEconomia.padrao().comSaldoInicial(1_000_000),
                () -> tick[0], Vigia.NENHUM, RegrasBolsa.padrao(), new Random(11));
        IdConta conta = IdConta.jogador(new UUID(0, 1));
        economia.abrirConta(conta);
        for (int i = 0; i < 200; i++) {
            tick[0] += 1_200;
            economia.atualizarMercado();
            if (i == 110) {
                for (String empresa : new String[]{"RFND", "FSRS", "TRGD"}) {
                    economia.comprarAcoes(new Pedido("kscash", empresa), conta, empresa, 12,
                            Long.MAX_VALUE);
                }
            } else if (i == 170) {
                economia.venderAcoes(new Pedido("kscash", "venda"), conta, "TRGD", 12, 0);
                economia.noticiaNoMercado("FRLN", false);
            } else if (i == 190) {
                economia.noticiaNoMercado("RFND", true);
            }
        }
        FriendlyByteBuf dados = new FriendlyByteBuf(Unpooled.buffer());
        new PainelDaBolsa(economia.painelDaBolsa(conta)).escrever(dados);
        painelDeExemplo = PainelDaBolsa.ler(dados).painel();
        return painelDeExemplo;
    }

    private static TelaDoTelefone bolsa(Minecraft jogo, PaginaDoTelefone pagina) {
        return bolsa(jogo, pagina, pedido -> { });
    }

    /** Abre a KS Bolsa com os dados de exemplo e, se pedida, uma das telas de dentro. */
    private static TelaDoTelefone bolsa(Minecraft jogo, PaginaDoTelefone pagina,
                                        Consumer<Object> envio) {
        TelaDoTelefone tela = new TelaDoTelefone(estado(EstadoDoTelefone.Acesso.LIBERADO, ""),
                envio);
        jogo.setScreen(tela);
        tela.abrirApp(AppsDoTelefone.todos().get(2));
        tela.receber(new PainelDaBolsa(painelDeExemplo()));
        tela.receber(conta());
        if (pagina != null) {
            tela.abrir(pagina);
        }
        return tela;
    }

    /** Tocar no gráfico pequeno deita o telefone; voltar põe de pé. */
    private static void graficoDeitado(Minecraft jogo) {
        TelaDoTelefone tela = bolsa(jogo, new BolsaEmpresa("FSRS"));
        tela.mouseClicked(tela.esquerda() + tela.largura() / 2.0, tela.topo() + 60, 0);
        exigir(tela.pagina() instanceof BolsaGrafico
                && tela.larguraDoAparelho() > tela.alturaDoAparelho(),
                "O gráfico não deitou o telefone");
        tela.voltar();
        exigir(tela.larguraDoAparelho() < tela.alturaDoAparelho(), "O telefone não levantou");
        tela.mouseClicked(tela.esquerda() + tela.largura() / 2.0, tela.topo() + 60, 0);
    }

    /** Confirmação, senha e, se pedido, a resposta do servidor com o comprovante. */
    private static void ordemDeCompra(Minecraft jogo, boolean responder) {
        List<Object> pedidos = new ArrayList<>();
        TelaDoTelefone tela = bolsa(jogo, new BolsaConfirmacao("FSRS", true, 3), pedidos::add);
        tela.mouseClicked(tela.esquerda() + tela.largura() / 2.0, tela.topo() + 132, 0);
        exigir(tela.pagina() instanceof BancoSenha, "A confirmação não pediu a senha");
        if (!responder) {
            digitar(tela, "12");
            return;
        }
        digitar(tela, "1234");
        tela.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        PedidoDaBolsa ordem = pedidos.stream()
                .filter(p -> p instanceof PedidoDaBolsa b && b.acao() == PedidoDaBolsa.Acao.COMPRAR)
                .map(PedidoDaBolsa.class::cast).findFirst().orElse(null);
        exigir(ordem != null && ordem.empresa().equals("FSRS") && ordem.quantidade() == 3
                && ordem.senha().equals("1234") && ordem.limite() > 0,
                "Pedido de compra errado: " + pedidos);
        // O limite tem 1% de folga sobre o total mostrado na confirmação.
        tela.receber(ResultadoDoBanco.feito(ordem.pedido(), "1A2B3C4D", 240_000,
                ordem.limite() * 100 / 101, 0));
        exigir(tela.pagina() instanceof BancoRecibo, "O comprovante não apareceu");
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

    /** A tela de senha do caixa; confere que ela e o botão "Sair" falam com o caixa. */
    private static void caixaComSenha(Minecraft jogo) {
        List<Object> pedidos = new ArrayList<>();
        TelaDoCaixa tela = new TelaDoCaixa(estado(EstadoDoTelefone.Acesso.PEDIR_SENHA, ""),
                pedidos::add);
        jogo.setScreen(tela);
        digitar(tela, "1234");
        tela.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        exigir(pedidos.contains(new PedidoDoCaixa(PedidoDoCaixa.Acao.ENTRAR, "1234")),
                "A senha não foi pedida pelo caixa: " + pedidos);
        double barra = tela.topo() + tela.altura() + 9;
        tela.mouseClicked(tela.esquerda() + tela.largura() * 3 / 4.0, barra, 0);
        exigir(pedidos.contains(new PedidoDoCaixa(PedidoDoCaixa.Acao.FECHAR, ""))
                && jogo.screen != tela, "Sair não fechou o caixa: " + pedidos);
        jogo.setScreen(new TelaDoCaixa(estado(EstadoDoTelefone.Acesso.PEDIR_SENHA,
                "kscash.senha.erro.errada"), pedido -> { }));
    }

    /** O caixa já com a senha digitada, com dados de exemplo. */
    private static TelaDoCaixa caixa(Minecraft jogo, PaginaDoTelefone pagina) {
        return caixa(jogo, pagina, pedido -> { });
    }

    private static TelaDoCaixa caixa(Minecraft jogo, PaginaDoTelefone pagina,
                                     Consumer<Object> envio) {
        TelaDoCaixa tela = new TelaDoCaixa(estado(EstadoDoTelefone.Acesso.LIBERADO, ""), envio);
        tela.usarNotasDeExemplo(new int[]{3, 2, 0, 7});
        jogo.setScreen(tela);
        tela.receber(conta());
        tela.receber(new Destinatarios(pessoas()));
        if (pagina != null) {
            tela.abrir(pagina);
        }
        return tela;
    }

    /** A senha do saque, com o pedido no caminho; confere o que foi pedido. */
    private static void sacando(Minecraft jogo) {
        List<Object> pedidos = new ArrayList<>();
        TelaDoCaixa tela = caixa(jogo, new CaixaConfirmarSaque(17_100), pedidos::add);
        tela.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        digitar(tela, "1234");
        tela.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        exigir(pedidos.stream().anyMatch(p -> p instanceof PedidoDoBanco b
                && b.acao() == PedidoDoBanco.Acao.SACAR && b.noCaixa() && b.valor() == 17_100
                && b.senha().equals("1234")), "Pedido de saque errado: " + pedidos);
    }

    /** O botão do menu leva à 2ª via, e a senha manda o pedido certo. */
    private static void segundaVia(Minecraft jogo) {
        List<Object> pedidos = new ArrayList<>();
        TelaDoCaixa tela = caixa(jogo, null, pedidos::add);
        // O sexto botão do menu.
        tela.mouseClicked(tela.esquerda() + tela.largura() / 2.0, tela.topo() + 42 + 5 * 22 + 8,
                0);
        exigir(tela.pagina() instanceof CaixaSegundaVia, "O botão da 2ª via não abriu");
        tela.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        digitar(tela, "1234");
        tela.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        exigir(pedidos.stream().anyMatch(p -> p instanceof PedidoDoBanco b
                && b.acao() == PedidoDoBanco.Acao.SEGUNDA_VIA && b.noCaixa()
                && b.senha().equals("1234")), "Pedido de 2ª via errado: " + pedidos);
        // Foto da confirmação, antes da senha.
        caixa(jogo, new CaixaSegundaVia());
    }

    /** O depósito com algumas notas escolhidas. */
    private static void deposito(Minecraft jogo) {
        TelaDoCaixa tela = caixa(jogo, new CaixaDeposito());
        double mais = tela.esquerda() + 123;
        for (int linha : new int[]{0, 0, 1, 3, 3, 3}) {
            tela.mouseClicked(mais, tela.topo() + 14 + linha * 24, 0);
        }
    }

    private static void exigir(boolean condicao, String problema) {
        if (!condicao) {
            throw new IllegalStateException(problema);
        }
    }

    /** Os itens novos e o bloco do caixa, para conferir as texturas sem abrir um mundo. */
    private static final class Vitrine extends Screen {
        private Vitrine() {
            super(Component.literal("Vitrine"));
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float parcial) {
            g.fill(0, 0, width, height, 0xFF8B8B8B);
            List<ItemStack> itens = List.of(new ItemStack(KSCashItens.CAIXA_ELETRONICO.get()),
                    new ItemStack(KSCashItens.nota(1)), new ItemStack(KSCashItens.nota(20)),
                    new ItemStack(KSCashItens.nota(50)), new ItemStack(KSCashItens.nota(100)),
                    new ItemStack(KSCashItens.CARTAO_KS.get()));
            for (int i = 0; i < itens.size(); i++) {
                g.pose().pushPose();
                g.pose().translate(width / 2.0F - 90 + i * 30, height / 2.0F - 105, 0);
                g.pose().scale(2, 2, 1);
                g.renderItem(itens.get(i), 0, 0);
                g.pose().popPose();
            }
            desenharCaixa(g, width / 2.0F - 40, 30);
            desenharCaixa(g, width / 2.0F + 40, -30);
        }

        /** As duas metades do bloco, de frente, viradas um pouco para mostrar o lado. */
        private void desenharCaixa(GuiGraphics g, float x, float giro) {
            PoseStack pose = g.pose();
            pose.pushPose();
            pose.translate(x, height / 2.0F + 80, 200);
            pose.scale(52, -52, 52);
            pose.mulPose(Axis.XP.rotationDegrees(15));
            // A frente do bloco aponta para o norte; a câmera olha do sul.
            pose.mulPose(Axis.YP.rotationDegrees(180 + giro));
            pose.translate(-0.5F, 0, -0.5F);
            Lighting.setupFor3DItems();
            BlockState base = KSCashBlocos.CAIXA_ELETRONICO.get().defaultBlockState();
            for (DoubleBlockHalf metade : DoubleBlockHalf.values()) {
                pose.pushPose();
                pose.translate(0, metade == DoubleBlockHalf.UPPER ? 1 : 0, 0);
                minecraft.getBlockRenderer().renderSingleBlock(
                        base.setValue(CaixaEletronicoBlock.METADE, metade), pose,
                        g.bufferSource(), 0xF000F0, OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
            g.flush();
            pose.popPose();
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
        return new ContaDoBanco("Jogador_Exemplo", "7F3A91C2", 123_456, 480_000, List.of(
                new ContaDoBanco.Linha(TipoMovimento.SAQUE, 289_000, -17_100, "",
                        "Saque no caixa eletrônico", "77777777"),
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
                new ContaDoBanco.Linha(TipoMovimento.DEPOSITO, 1_000, 6_000, "",
                        "Depósito no caixa eletrônico", "88888888"),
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
