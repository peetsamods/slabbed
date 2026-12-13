package com.slabbed.mixed;

import net.fabricmc.fabric.api.rendering.data.v1.RenderAttachmentBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.SlabType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;

public final class MixedSlabEntity extends BlockEntity implements RenderAttachmentBlockEntity {
    public record Materials(BlockState bottom, BlockState top) { }

    private volatile Materials materials;

    public MixedSlabEntity(BlockPos pos, BlockState state) {
        super(MixedSlabs.ENTITY_TYPE, pos, state);
    }

    public Materials materials() {
        return materials;
    }

    @Override
    public Object getRenderAttachmentData() {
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
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.writeNbt(nbt, registries);
        Materials saved = materials;
        if (saved != null) {
            nbt.put("bottom", NbtHelper.fromBlockState(saved.bottom()));
            nbt.put("top", NbtHelper.fromBlockState(saved.top()));
        }
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.readNbt(nbt, registries);
        var blocks = registries.getWrapperOrThrow(RegistryKeys.BLOCK);
        BlockState bottom = nbt.contains("bottom", NbtElement.COMPOUND_TYPE)
                ? NbtHelper.toBlockState(blocks, nbt.getCompound("bottom")) : null;
        BlockState top = nbt.contains("top", NbtElement.COMPOUND_TYPE)
                ? NbtHelper.toBlockState(blocks, nbt.getCompound("top")) : null;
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
