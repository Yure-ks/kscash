package io.github.yure_ks.kscash.teste;

import io.github.yure_ks.kscash.KSCash;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/** Testes executados dentro de um servidor Minecraft, na compilação automática. */
@GameTestHolder(KSCash.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KSCashTestes {

    @GameTest(template = "vazio")
    public static void telefoneRegistrado(GameTestHelper ajudante) {
        ResourceLocation telefone = ResourceLocation.fromNamespaceAndPath(KSCash.MOD_ID, "telefone_ks");
        if (!ForgeRegistries.ITEMS.containsKey(telefone)) {
            ajudante.fail("O item Telefone KS não foi registrado");
        }
        ajudante.succeed();
    }
}
