package io.github.yure_ks.kscash.conteudo;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Uma nota de KS MONEY. Só leva a série do saque; quanto ela vale de verdade é o banco
 * que sabe, então copiar o item não cria dinheiro.
 */
public final class NotaItem extends Item {
    private static final String SERIE = "kscashSerie";

    private final int valor;

    public NotaItem(int valor, Properties propriedades) {
        super(propriedades);
        this.valor = valor;
    }

    /** O valor da nota em K$ inteiros. */
    public int valor() {
        return valor;
    }

    public static Optional<UUID> serie(ItemStack item) {
        CompoundTag dados = item.getTag();
        return dados != null && dados.hasUUID(SERIE)
                ? Optional.of(dados.getUUID(SERIE)) : Optional.empty();
    }

    public static ItemStack criar(int valor, UUID serie, int quantidade) {
        ItemStack notas = new ItemStack(KSCashItens.nota(valor), quantidade);
        notas.getOrCreateTag().putUUID(SERIE, serie);
        return notas;
    }

    @Override
    public void appendHoverText(ItemStack item, @Nullable Level mundo, List<Component> linhas,
                                TooltipFlag detalhes) {
        linhas.add(serie(item)
                .map(s -> Component.translatable("kscash.nota.serie",
                        s.toString().substring(0, 8).toUpperCase(Locale.ROOT)))
                .orElseGet(() -> Component.translatable("kscash.nota.sem_serie"))
                .withStyle(ChatFormatting.GRAY));
    }
}
