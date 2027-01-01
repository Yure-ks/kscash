package io.github.yure_ks.kscash.conteudo;

import io.github.yure_ks.kscash.KSCash;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Itens do KScash. */
public final class KSCashItens {
    private static final DeferredRegister<Item> ITENS =
            DeferredRegister.create(ForgeRegistries.ITEMS, KSCash.MOD_ID);

    public static final RegistryObject<Item> TELEFONE_KS = ITENS.register("telefone_ks",
            () -> new TelefoneKSItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> CAIXA_ELETRONICO = ITENS.register("caixa_eletronico",
            () -> new DoubleHighBlockItem(KSCashBlocos.CAIXA_ELETRONICO.get(),
                    new Item.Properties()));

    // Fora da aba do criativo: o cartão só vem do caixa, já com dono.
    public static final RegistryObject<Item> CARTAO_KS = ITENS.register("cartao_ks",
            () -> new CartaoKSItem(new Item.Properties().stacksTo(1)));

    // As notas ficam fora da aba do criativo: sem série, não valem nada.
    private static final RegistryObject<Item> NOTA_1 = notaDe(1);
    private static final RegistryObject<Item> NOTA_20 = notaDe(20);
    private static final RegistryObject<Item> NOTA_50 = notaDe(50);
    private static final RegistryObject<Item> NOTA_100 = notaDe(100);

    private static RegistryObject<Item> notaDe(int valor) {
        return ITENS.register("nota_" + valor, () -> new NotaItem(valor, new Item.Properties()));
    }

    /** O item da nota deste valor, em K$ inteiros. */
    public static Item nota(int valor) {
        return switch (valor) {
            case 1 -> NOTA_1.get();
            case 20 -> NOTA_20.get();
            case 50 -> NOTA_50.get();
            case 100 -> NOTA_100.get();
            default -> throw new IllegalArgumentException("Não há nota de " + valor);
        };
    }

    public static void registrar(IEventBus barramento) {
        ITENS.register(barramento);
    }

    private KSCashItens() {
    }
}
