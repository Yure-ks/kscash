package io.github.yure_ks.kscash.teste;

import io.github.yure_ks.kscash.KSCash;
import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.KSCashAcesso;
import io.github.yure_ks.kscash.api.KSCashApi;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resultado;
import io.github.yure_ks.kscash.api.evento.KSCashEvento;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.RegrasEconomia;
import io.github.yure_ks.kscash.nucleo.Vigia;
import io.github.yure_ks.kscash.servidor.ApiKSCash;
import io.github.yure_ks.kscash.servidor.Armazenamento;
import io.github.yure_ks.kscash.servidor.AvisosForge;
import io.github.yure_ks.kscash.servidor.Persistencia;
import io.github.yure_ks.kscash.servidor.ServicoEconomia;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Testes executados dentro de um servidor Minecraft, na compilação automática. */
@GameTestHolder(KSCash.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KSCashTestes {

    @GameTest(template = "vazio")
    public static void telefoneRegistrado(GameTestHelper ajudante) {
        ResourceLocation telefone = ResourceLocation.fromNamespaceAndPath(KSCash.MOD_ID, "telefone_ks");
        if (!ForgeRegistries.ITEMS.containsKey(telefone)) {
            ajudante.fail("O item Ks phone não foi registrado");
        }
        ajudante.succeed();
    }

    /** A API dentro do jogo: os avisos do Forge chegam e conseguem cancelar. */
    @GameTest(template = "vazio")
    public static void apiAvisaECancela(GameTestHelper ajudante) {
        MinecraftServer servidor = ajudante.getLevel().getServer();
        Economia economia = new Economia(RegrasEconomia.padrao(),
                () -> servidor.overworld().getGameTime(), new AvisosForge());
        KSCashApi api = new ApiKSCash(economia, servidor::isSameThread);
        IdConta jogador = IdConta.jogador(UUID.randomUUID());

        List<KSCashEvento.Depois> recebidos = new ArrayList<>();
        Consumer<KSCashEvento.Antes> barrar = aviso -> {
            if (jogador.equals(aviso.operacao().origem()) && aviso.operacao().valor() == 500) {
                aviso.setCanceled(true);
            }
        };
        Consumer<KSCashEvento.Depois> anotar = aviso -> {
            if (jogador.equals(aviso.operacao().origem())
                    || jogador.equals(aviso.operacao().destino())) {
                recebidos.add(aviso);
            }
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false,
                KSCashEvento.Antes.class, barrar);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false,
                KSCashEvento.Depois.class, anotar);
        try {
            economia.abrirConta(jogador);
            Resultado barrada = api.cobrar(new Cobranca(new Pedido("kscash_teste", "1"),
                    jogador, 500, null, "Teste")).resultado();
            if (barrada != Resultado.CANCELADA) {
                ajudante.fail("O aviso não cancelou a cobrança: " + barrada);
            }
            Resultado aceita = api.cobrar(new Cobranca(new Pedido("kscash_teste", "2"),
                    jogador, 700, null, "Teste")).resultado();
            if (aceita != Resultado.SUCESSO) {
                ajudante.fail("A cobrança falhou: " + aceita);
            }
            if (api.saldo(jogador).orElse(-1) != 9_300) {
                ajudante.fail("Saldo errado: " + api.saldo(jogador));
            }
            // Um aviso do saldo inicial e um da cobrança aceita.
            if (recebidos.size() != 2) {
                ajudante.fail("Avisos recebidos: " + recebidos.size());
            }
        } finally {
            MinecraftForge.EVENT_BUS.unregister(barrar);
            MinecraftForge.EVENT_BUS.unregister(anotar);
        }
        ajudante.succeed();
    }

    /** Os comandos mudam os saldos, e o que foi gravado no mundo pode ser lido de novo. */
    @GameTest(template = "vazio")
    public static void comandosEGravacao(GameTestHelper ajudante) {
        MinecraftServer servidor = ajudante.getLevel().getServer();
        ServicoEconomia servico = ServicoEconomia.atual().orElse(null);
        if (servico == null || KSCashAcesso.obter().isEmpty()) {
            ajudante.fail("O KScash não iniciou junto com o servidor");
            return;
        }
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        String a = "A_" + sufixo;
        String b = "B_" + sufixo;

        rodar(ajudante, "kscash teste criar " + a, 1);
        rodar(ajudante, "kscash teste criar " + b, 1);
        rodar(ajudante, "kscash adicionar " + a + " 50,00", 1);
        rodar(ajudante, "kscash retirar " + a + " 20", 1);
        rodar(ajudante, "kscash teste transferir " + a + " " + b + " K$ 30", 1);
        rodar(ajudante, "kscash retirar " + a + " 100000", 0);
        rodar(ajudante, "kscash adicionar " + a + " dez", 0);
        rodar(ajudante, "kscash saldo " + a, 1);
        rodar(ajudante, "kscash extrato " + a, 1);
        rodar(ajudante, "kscash economia", 1);
        rodar(ajudante, "kscash copias", 1);
        rodar(ajudante, "kscash restaurar 1", 0);

        conferirSaldo(ajudante, servico.economia(), a, 10_000);
        conferirSaldo(ajudante, servico.economia(), b, 13_000);

        if (!servico.salvar()) {
            ajudante.fail("A gravação falhou");
        }
        Economia relida = new Economia(RegrasEconomia.padrao(),
                () -> servidor.overworld().getGameTime(), Vigia.NENHUM);
        new Persistencia(relida, new Armazenamento(servico.pasta())).carregar();
        if (relida.motivoDoBloqueio().isPresent()) {
            ajudante.fail("Não leu o que gravou: " + relida.motivoDoBloqueio().get());
        }
        conferirSaldo(ajudante, relida, a, 10_000);
        conferirSaldo(ajudante, relida, b, 13_000);
        try {
            String registro = Files.readString(servico.pasta().resolve("administracao.log"));
            if (!registro.contains("| /kscash adicionar " + a + " 50,00 | feito")
                    || !registro.contains("| /kscash retirar " + a + " 100000 | recusado")) {
                ajudante.fail("Ação de administrador sem registro: " + registro);
            }
        } catch (IOException erro) {
            ajudante.fail("Sem o registro de administração: " + erro);
        }
        ajudante.succeed();
    }

    private static void rodar(GameTestHelper ajudante, String comando, int esperado) {
        MinecraftServer servidor = ajudante.getLevel().getServer();
        int resultado = servidor.getCommands()
                .performPrefixedCommand(servidor.createCommandSourceStack(), comando);
        if (resultado != esperado) {
            ajudante.fail("/" + comando + " devolveu " + resultado);
        }
    }

    private static void conferirSaldo(GameTestHelper ajudante, Economia economia, String nome,
                                      long esperado) {
        long saldo = economia.procurarPorNome(nome)
                .map(conta -> economia.saldo(conta).orElse(-1))
                .orElse(-1L);
        if (saldo != esperado) {
            ajudante.fail("Saldo de " + nome + ": " + saldo + " em vez de " + esperado);
        }
    }
}
