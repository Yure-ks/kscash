package io.github.yure_ks.kscash.conteudo;

import io.github.yure_ks.kscash.servidor.ServicoTelefone;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * O Ks phone. Guarda de quem é a conta que ele abre: o telefone ganho na entrada já vem
 * com dono; o fabricado fica com quem usar primeiro.
 */
public final class TelefoneKSItem extends Item {
    private static final String DONO = "kscashDono";
    private static final String NOME = "kscashDonoNome";

    public TelefoneKSItem(Properties propriedades) {
        super(propriedades);
    }

    public static Optional<UUID> dono(ItemStack item) {
        CompoundTag dados = item.getTag();
        return dados != null && dados.hasUUID(DONO)
                ? Optional.of(dados.getUUID(DONO)) : Optional.empty();
    }

    public static String nomeDoDono(ItemStack item) {
        CompoundTag dados = item.getTag();
        return dados == null ? "" : dados.getString(NOME);
    }

    public static void definirDono(ItemStack item, UUID dono, String nome) {
        item.getOrCreateTag().putUUID(DONO, dono);
        item.getOrCreateTag().putString(NOME, nome);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level mundo, Player jogador,
                                                  InteractionHand mao) {
        ItemStack item = jogador.getItemInHand(mao);
        // Máquinas de outros mods usam "jogadores falsos", que não têm conta nem tela.
        if (jogador instanceof ServerPlayer real && !(real instanceof FakePlayer)) {
            ServicoTelefone.atual().ifPresent(servico -> servico.usarNaMao(real, item));
        }
        return InteractionResultHolder.sidedSuccess(item, mundo.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack item, @Nullable Level mundo, List<Component> linhas,
                                TooltipFlag detalhes) {
        linhas.add((dono(item).isPresent()
                ? Component.translatable("kscash.telefone.dono", nomeDoDono(item))
                : Component.translatable("kscash.telefone.sem_dono"))
                .withStyle(ChatFormatting.GRAY));
    }
}
