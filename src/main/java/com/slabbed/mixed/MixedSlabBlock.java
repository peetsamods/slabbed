package com.slabbed.mixed;

import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.context.LootWorldContext;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldView;

import java.util.List;

/** Two slab materials occupy one block and are recovered as their original items. */
public final class MixedSlabBlock extends Block implements BlockEntityProvider {
    public MixedSlabBlock(Settings settings) {
        super(settings);
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new MixedSlabEntity(pos, state);
    }

    @Override
    protected List<ItemStack> getDroppedStacks(BlockState state, LootWorldContext.Builder context) {
        var materials = context.getOptional(LootContextParameters.BLOCK_ENTITY) instanceof MixedSlabEntity entity
                ? entity.materials() : null;
        return materials == null ? List.of()
                : List.of(new ItemStack(materials.bottom().getBlock()), new ItemStack(materials.top().getBlock()));
    }

    @Override
    public ItemStack getPickStack(WorldView world, BlockPos pos, BlockState state, boolean includeData) {
        var materials = world.getBlockEntity(pos) instanceof MixedSlabEntity entity ? entity.materials() : null;
        return materials == null ? ItemStack.EMPTY : new ItemStack(materials.bottom().getBlock());
    }
}
