package com.slabbed.mixed;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.SlabType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.state.property.Properties;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.math.BlockPos;

public final class MixedSlabEntity extends BlockEntity {
    public record Materials(BlockState bottom, BlockState top) { }

    private volatile Materials materials;

    public MixedSlabEntity(BlockPos pos, BlockState state) {
        super(MixedSlabs.ENTITY_TYPE, pos, state);
    }

    public Materials materials() {
        return materials;
    }

    public void setMaterials(BlockState bottom, BlockState top) {
        materials = new Materials(half(bottom, SlabType.BOTTOM), half(top, SlabType.TOP));
        markDirty();
    }

    private static BlockState half(BlockState state, SlabType type) {
        return state.with(SlabBlock.TYPE, type).with(Properties.WATERLOGGED, false);
    }

    private static boolean isSavedSlab(BlockState state) {
        return state != null && state.getBlock() instanceof SlabBlock
                && state.contains(SlabBlock.TYPE) && state.contains(Properties.WATERLOGGED);
    }

    @Override
    protected void writeData(WriteView output) {
        super.writeData(output);
        Materials saved = materials;
        if (saved != null) {
            output.put("bottom", BlockState.CODEC, saved.bottom());
            output.put("top", BlockState.CODEC, saved.top());
        }
    }

    @Override
    protected void readData(ReadView input) {
        super.readData(input);
        BlockState bottom = input.read("bottom", BlockState.CODEC).orElse(null);
        BlockState top = input.read("top", BlockState.CODEC).orElse(null);
        materials = isSavedSlab(bottom) && isSavedSlab(top)
                ? new Materials(half(bottom, SlabType.BOTTOM), half(top, SlabType.TOP)) : null;
        if (world != null && world.isClient()) {
            BlockState state = getCachedState();
            world.updateListeners(pos, state, state, Block.NOTIFY_LISTENERS);
        }
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
        return createNbt(registries);
    }

    @Override
    public BlockEntityUpdateS2CPacket toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }
}
