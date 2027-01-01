package io.github.yure_ks.kscash.conteudo;

import io.github.yure_ks.kscash.cliente.TelaDoCartao;
import io.github.yure_ks.kscash.nucleo.Cartoes;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * O cartão do banco, entregue pelo caixa eletrônico. Leva o dono e o número; se o número
 * ainda vale é o servidor que sabe, então copiar ou fabricar o item não abre conta nenhuma.
 */
public final class CartaoKSItem extends Item {
    private static final String DONO = "kscashDono";
    private static final String NOME = "kscashDonoNome";
    private static final String NUMERO = "kscashNumero";

    public CartaoKSItem(Properties propriedades) {
        super(propriedades);
    }

    public static ItemStack criar(UUID dono, String nome, String numero) {
        ItemStack cartao = new ItemStack(KSCashItens.CARTAO_KS.get());
        CompoundTag dados = cartao.getOrCreateTag();
        dados.putUUID(DONO, dono);
        dados.putString(NOME, nome);
        dados.putString(NUMERO, numero);
        return cartao;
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

    public static String numero(ItemStack item) {
        CompoundTag dados = item.getTag();
        return dados == null ? "" : dados.getString(NUMERO);
    }

    /** Botão direito: mostra o cartão. Só o cliente precisa fazer alguma coisa. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level mundo, Player jogador,
                                                  InteractionHand mao) {
        ItemStack item = jogador.getItemInHand(mao);
        if (mundo.isClientSide()) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TelaDoCartao.abrir(item));
        }
        return InteractionResultHolder.sidedSuccess(item, mundo.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack item, @Nullable Level mundo, List<Component> linhas,
                                TooltipFlag detalhes) {
        if (dono(item).isEmpty()) {
            linhas.add(Component.translatable("kscash.cartao.sem_dono")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        linhas.add(Component.translatable("kscash.cartao.de", nomeDoDono(item))
                .withStyle(ChatFormatting.GRAY));
        linhas.add(Component.literal(Cartoes.formatar(numero(item)))
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
