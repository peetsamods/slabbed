package com.slabbed.mixed;

import com.slabbed.anchor.SlabAnchorAttachment;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.core.HolderGetter;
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
    private PendingPlacement pending;

    private record PendingPlacement(double height, Player player) { }

    public MixedSlabEntity(BlockPos pos, BlockState state) {
        super(MixedSlabs.ENTITY_TYPE.get(), pos, state);
    }

    public Materials materials() {
        return materials;
    }

    void setMaterials(BlockState bottom, BlockState top, double height, Player player) {
        materials = new Materials(half(bottom, SlabType.BOTTOM), half(top, SlabType.TOP));
        pending = new PendingPlacement(height, player);
        setChanged();
    }

    /** Publish the original slab seat after the placement snapshot has been accepted. */
    void finishPlacement() {
        Level level = getLevel();
        if (pending == null || level == null || level.isClientSide()) {
            return;
        }
        PendingPlacement placement = pending;
        pending = null;
        BlockPos pos = getBlockPos();
        BlockState state = getBlockState();
        SlabAnchorAttachment.writePlacementDy(level, pos, placement.height());
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        var sounds = state.getSounds(level);
        sounds.placeSound().ifPresent(sound -> level.playSound(null, pos, sound, SoundSource.BLOCKS,
                (sounds.volume() + 1.0f) / 2.0f, sounds.pitch() * 0.8f));
        level.gameEvent(placement.player(), GameEvent.BLOCK_PLACE, pos);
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
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
