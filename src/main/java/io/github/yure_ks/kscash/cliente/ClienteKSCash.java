package io.github.yure_ks.kscash.cliente;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.yure_ks.kscash.KSCash;
import io.github.yure_ks.kscash.api.cliente.AppDoTelefone;
import io.github.yure_ks.kscash.api.cliente.AppsDoTelefone;
import io.github.yure_ks.kscash.api.cliente.PaginaDoTelefone;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

import java.util.function.Supplier;

/** Preparação do cliente: a tecla do telefone e os apps do próprio KScash. */
@Mod.EventBusSubscriber(modid = KSCash.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD,
        value = Dist.CLIENT)
public final class ClienteKSCash {
    static final KeyMapping TECLA = new KeyMapping("key.kscash.telefone",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M,
            "key.categories.kscash");

    @SubscribeEvent
    public static void registrarTeclas(RegisterKeyMappingsEvent evento) {
        evento.register(TECLA);
    }

    @SubscribeEvent
    public static void preparar(FMLClientSetupEvent evento) {
        evento.enqueueWork(() -> {
            app("ksbank", 0xFF0F6E56, () -> new PaginaDeTexto(
                    Component.translatable("kscash.app.ksbank"),
                    t -> Component.translatable("kscash.tela.ola", t.nomeDaConta()),
                    Component.translatable("kscash.tela.ksbank_em_breve")));
            app("ksms", 0xFF185FA5, () -> emBreve("kscash.app.ksms"));
            app("ksbolsa", 0xFF854F0B, () -> emBreve("kscash.app.ksbolsa"));
        });
    }

    private static PaginaDoTelefone emBreve(String nome) {
        return new PaginaDeTexto(Component.translatable(nome),
                t -> Component.translatable("kscash.tela.em_breve"), Component.empty());
    }

    private static void app(String nome, int cor, Supplier<PaginaDoTelefone> pagina) {
        AppsDoTelefone.registrar(new AppDoTelefone(
                ResourceLocation.fromNamespaceAndPath(KSCash.MOD_ID, nome),
                Component.translatable("kscash.app." + nome),
                ResourceLocation.fromNamespaceAndPath(KSCash.MOD_ID,
                        "textures/gui/app/" + nome + ".png"),
                cor, true, pagina));
    }

    private ClienteKSCash() {
    }
}
