package com.slabbed.mixed;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.List;

/** A filled cell. Its two original slab items are recovered when the cell is mined. */
public final class MixedSlabBlock extends Block implements EntityBlock {
    public MixedSlabBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MixedSlabEntity(pos, state);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        if (!state.is(oldState.getBlock()) && level.getBlockEntity(pos) instanceof MixedSlabEntity mixed) {
            mixed.finishPlacement();
        }
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MixedSlabEntity entity
                && entity.materials() != null) {
            return List.of(new ItemStack(entity.materials().bottom().getBlock()),
                    new ItemStack(entity.materials().top().getBlock()));
        }
        return List.of();
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean data) {
        if (level.getBlockEntity(pos) instanceof MixedSlabEntity entity && entity.materials() != null) {
            return new ItemStack(entity.materials().bottom().getBlock());
        }
        return ItemStack.EMPTY;
    }
}
