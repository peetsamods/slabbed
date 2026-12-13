package com.slabbed.mixed;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.SlabType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.state.property.Properties;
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
    protected void writeNbt(NbtCompound output, RegistryWrapper.WrapperLookup registries) {
        super.writeNbt(output, registries);
        Materials saved = materials;
        if (saved != null) {
            output.put("bottom", NbtHelper.fromBlockState(saved.bottom()));
            output.put("top", NbtHelper.fromBlockState(saved.top()));
        }
    }

    @Override
    protected void readNbt(NbtCompound input, RegistryWrapper.WrapperLookup registries) {
        super.readNbt(input, registries);
        var blocks = registries.getOrThrow(RegistryKeys.BLOCK);
        BlockState bottom = input.get("bottom") instanceof NbtCompound lower ? NbtHelper.toBlockState(blocks, lower) : null;
        BlockState top = input.get("top") instanceof NbtCompound upper ? NbtHelper.toBlockState(blocks, upper) : null;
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
