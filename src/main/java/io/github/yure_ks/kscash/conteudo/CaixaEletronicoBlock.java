package io.github.yure_ks.kscash.conteudo;

import io.github.yure_ks.kscash.servidor.ServicoTelefone;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.util.FakePlayer;

import javax.annotation.Nullable;

/**
 * O Caixa Eletrônico KS, com dois blocos de altura. Só o modo criativo o quebra, e não há
 * receita: quem decide onde há bancos é o administrador.
 */
public final class CaixaEletronicoBlock extends HorizontalDirectionalBlock {
    public static final EnumProperty<DoubleBlockHalf> METADE =
            BlockStateProperties.DOUBLE_BLOCK_HALF;

    public CaixaEletronicoBlock(Properties propriedades) {
        super(propriedades);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(METADE, DoubleBlockHalf.LOWER));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> estados) {
        estados.add(FACING, METADE);
    }

    /** Só cabe onde o bloco de cima também está livre. A frente fica virada para quem põe. */
    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext contexto) {
        BlockPos posicao = contexto.getClickedPos();
        Level mundo = contexto.getLevel();
        if (posicao.getY() >= mundo.getMaxBuildHeight() - 1
                || !mundo.getBlockState(posicao.above()).canBeReplaced(contexto)) {
            return null;
        }
        return defaultBlockState().setValue(FACING, contexto.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level mundo, BlockPos posicao, BlockState estado,
                            @Nullable LivingEntity quem, ItemStack item) {
        mundo.setBlock(posicao.above(), estado.setValue(METADE, DoubleBlockHalf.UPPER),
                Block.UPDATE_ALL);
    }

    /** Uma metade não existe sem a outra. */
    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState estado, Direction lado, BlockState vizinho,
                                  LevelAccessor mundo, BlockPos posicao, BlockPos posicaoVizinha) {
        DoubleBlockHalf metade = estado.getValue(METADE);
        Direction outra = metade == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN;
        if (lado == outra && !(vizinho.is(this) && vizinho.getValue(METADE) != metade)) {
            return Blocks.AIR.defaultBlockState();
        }
        return estado;
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState estado, Level mundo, BlockPos posicao, Player jogador,
                                 InteractionHand mao, BlockHitResult onde) {
        // Máquinas de outros mods usam "jogadores falsos", que não têm conta nem tela.
        if (jogador instanceof ServerPlayer real && !(real instanceof FakePlayer)) {
            BlockPos base = estado.getValue(METADE) == DoubleBlockHalf.LOWER
                    ? posicao : posicao.below();
            ServicoTelefone.atual().ifPresent(servico -> servico.caixa().usar(real, base));
        }
        return InteractionResult.sidedSuccess(mundo.isClientSide());
    }
}
