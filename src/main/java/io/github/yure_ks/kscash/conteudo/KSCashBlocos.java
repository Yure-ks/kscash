package io.github.yure_ks.kscash.conteudo;

import io.github.yure_ks.kscash.KSCash;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Blocos do KScash. */
public final class KSCashBlocos {
    private static final DeferredRegister<Block> BLOCOS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, KSCash.MOD_ID);

    /** Inquebrável como a rocha-mãe: nem explosões nem pistões o tiram do lugar. */
    public static final RegistryObject<Block> CAIXA_ELETRONICO = BLOCOS.register(
            "caixa_eletronico", () -> new CaixaEletronicoBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(-1.0F, 3_600_000.0F)
                    .noLootTable()
                    .pushReaction(PushReaction.BLOCK)
                    .sound(SoundType.METAL)
                    .isValidSpawn((estado, mundo, posicao, tipo) -> false)));

    public static void registrar(IEventBus barramento) {
        BLOCOS.register(barramento);
    }

    private KSCashBlocos() {
    }
}
