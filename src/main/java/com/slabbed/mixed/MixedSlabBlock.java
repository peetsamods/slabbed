package com.slabbed.mixed;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/** Two slab halves occupy one cell and drop their original items. */
public final class MixedSlabBlock extends Block implements EntityBlock {
    public MixedSlabBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MixedSlabEntity(pos, state);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        if (!state.is(oldState.getBlock()) && level.getBlockEntity(pos) instanceof MixedSlabEntity mixed) {
            mixed.finishPlacement();
        }
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder context) {
        if (context.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MixedSlabEntity entity
                && entity.materials() != null) {
            return List.of(new ItemStack(entity.materials().bottom().getBlock()),
                    new ItemStack(entity.materials().top().getBlock()));
        }
        return List.of();
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof MixedSlabEntity entity && entity.materials() != null) {
            return new ItemStack(entity.materials().bottom().getBlock());
        }
        return ItemStack.EMPTY;
    }
}
