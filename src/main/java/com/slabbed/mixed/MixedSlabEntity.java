package com.slabbed.mixed;

import com.slabbed.anchor.SlabPlacementHeightAttachment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.gameevent.GameEvent;

public final class MixedSlabEntity extends BlockEntity {
    public record Materials(BlockState bottom, BlockState top) { }
    private record Placement(int halfSteps, Player player) { }

    private volatile Materials materials;
    private Placement pending;

    public MixedSlabEntity(BlockPos pos, BlockState state) {
        super(MixedSlabs.ENTITY.get(), pos, state);
    }

    public Materials materials() {
        return materials;
    }

    void setMaterials(BlockState bottom, BlockState top, int halfSteps, Player player) {
        materials = new Materials(half(bottom, SlabType.BOTTOM), half(top, SlabType.TOP));
        pending = new Placement(halfSteps, player);
        setChanged();
    }

    /** NeoForge calls onPlace after it accepts the snapshot transaction. */
    void finishPlacement() {
        if (pending == null || !(level instanceof ServerLevel server)) {
            return;
        }
        Placement placement = pending;
        pending = null;
        BlockPos pos = getBlockPos();
        var chunk = server.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        SlabPlacementHeightAttachment.putHalfSteps(chunk, pos, placement.halfSteps());
        BlockState state = getBlockState();
        server.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        var sound = state.getSoundType();
        server.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS,
                (sound.getVolume() + 1.0f) / 2.0f, sound.getPitch() * 0.8f);
        server.gameEvent(GameEvent.BLOCK_PLACE, pos, GameEvent.Context.of(placement.player(), state));
    }

    private static BlockState half(BlockState state, SlabType type) {
        return state.setValue(SlabBlock.TYPE, type).setValue(BlockStateProperties.WATERLOGGED, false);
    }

    private static boolean isSavedSlab(BlockState state) {
        return state != null && state.getBlock() instanceof SlabBlock
                && state.hasProperty(SlabBlock.TYPE) && state.hasProperty(BlockStateProperties.WATERLOGGED);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        Materials saved = materials;
        if (saved != null) {
            tag.put("bottom", NbtUtils.writeBlockState(saved.bottom()));
            tag.put("top", NbtUtils.writeBlockState(saved.top()));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        var blocks = registries.lookupOrThrow(Registries.BLOCK);
        BlockState bottom = tag.contains("bottom", Tag.TAG_COMPOUND)
                ? NbtUtils.readBlockState(blocks, tag.getCompound("bottom")) : null;
        BlockState top = tag.contains("top", Tag.TAG_COMPOUND)
                ? NbtUtils.readBlockState(blocks, tag.getCompound("top")) : null;
        materials = isSavedSlab(bottom) && isSavedSlab(top)
                ? new Materials(half(bottom, SlabType.BOTTOM), half(top, SlabType.TOP)) : null;
        if (level != null && level.isClientSide()) {
            requestModelDataUpdate();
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
