package io.github.yure_ks.kscash.conteudo;

import io.github.yure_ks.kscash.KSCash;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** Aba do KScash no inventário do modo criativo. */
public final class KSCashAbas {
    private static final DeferredRegister<CreativeModeTab> ABAS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, KSCash.MOD_ID);

    public static final RegistryObject<CreativeModeTab> PRINCIPAL = ABAS.register("principal",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.kscash"))
                    .icon(() -> KSCashItens.TELEFONE_KS.get().getDefaultInstance())
                    .displayItems((parametros, saida) -> {
                        saida.accept(KSCashItens.TELEFONE_KS.get());
                        saida.accept(KSCashItens.CAIXA_ELETRONICO.get());
                    })
                    .build());

    public static void registrar(IEventBus barramento) {
        ABAS.register(barramento);
    }

    private KSCashAbas() {
    }
}
