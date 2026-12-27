package io.github.yure_ks.kscash.teste;

import io.github.yure_ks.kscash.KSCash;
import io.github.yure_ks.kscash.api.Cobranca;
import io.github.yure_ks.kscash.api.IdConta;
import io.github.yure_ks.kscash.api.KSCashApi;
import io.github.yure_ks.kscash.api.Pedido;
import io.github.yure_ks.kscash.api.Resultado;
import io.github.yure_ks.kscash.api.evento.KSCashEvento;
import io.github.yure_ks.kscash.nucleo.Economia;
import io.github.yure_ks.kscash.nucleo.RegrasEconomia;
import io.github.yure_ks.kscash.servidor.ApiKSCash;
import io.github.yure_ks.kscash.servidor.AvisosForge;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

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
}
