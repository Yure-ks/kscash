package io.github.yure_ks.kscash.cliente;

import io.github.yure_ks.kscash.KSCash;
import io.github.yure_ks.kscash.api.cliente.AppsDoTelefone;
import io.github.yure_ks.kscash.nucleo.CaixaDeAvisos;
import io.github.yure_ks.kscash.rede.EstadoDoTelefone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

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
            default -> jogo.stop();
        }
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
