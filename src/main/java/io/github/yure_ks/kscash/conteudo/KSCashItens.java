package io.github.yure_ks.kscash.conteudo;

import io.github.yure_ks.kscash.KSCash;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Itens do KScash. */
public final class KSCashItens {
    private static final DeferredRegister<Item> ITENS =
            DeferredRegister.create(ForgeRegistries.ITEMS, KSCash.MOD_ID);

    /** Por enquanto só o item. A tela do telefone chega na Etapa 5. */
    public static final RegistryObject<Item> TELEFONE_KS =
            ITENS.register("telefone_ks", () -> new Item(new Item.Properties().stacksTo(1)));

    public static void registrar(IEventBus barramento) {
        ITENS.register(barramento);
    }

    private KSCashItens() {
    }
}
