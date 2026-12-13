package com.slabbed.mixed;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class MixedSlabEntity extends BlockEntity {
    public record Materials(BlockState bottom, BlockState top) {
    }

    private volatile Materials materials;

    public MixedSlabEntity(BlockPos pos, BlockState state) {
        super(MixedSlabs.ENTITY_TYPE, pos, state);
    }

    public Materials materials() {
        return materials;
    }

    public void setMaterials(BlockState bottom, BlockState top) {
        materials = new Materials(half(bottom, SlabType.BOTTOM), half(top, SlabType.TOP));
        setChanged();
    }

    private static BlockState half(BlockState state, SlabType type) {
        return state.setValue(SlabBlock.TYPE, type).setValue(BlockStateProperties.WATERLOGGED, false);
    }

    private static boolean isSavedSlab(BlockState state) {
        return state != null && state.getBlock() instanceof SlabBlock
                && state.hasProperty(SlabBlock.TYPE) && state.hasProperty(BlockStateProperties.WATERLOGGED);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        Materials saved = materials;
        if (saved != null) {
            output.store("bottom", BlockState.CODEC, saved.bottom());
            output.store("top", BlockState.CODEC, saved.top());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        BlockState bottom = input.read("bottom", BlockState.CODEC).orElse(null);
        BlockState top = input.read("top", BlockState.CODEC).orElse(null);
        materials = isSavedSlab(bottom) && isSavedSlab(top)
                ? new Materials(half(bottom, SlabType.BOTTOM), half(top, SlabType.TOP)) : null;
        Level level = getLevel();
        if (level != null && level.isClientSide()) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(getBlockPos(), state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
