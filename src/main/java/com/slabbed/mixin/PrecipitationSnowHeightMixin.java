package com.slabbed.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.compat.CompatHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Only the first snowfall on an explicitly moved surface inherits its recorded height (LAW.md). */
@Mixin(ServerLevel.class)
public abstract class PrecipitationSnowHeightMixin {
    @WrapOperation(method = "tickPrecipitation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate("
                    + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean slabbed$seatNewSnow(ServerLevel level, BlockPos pos, BlockState state,
                                         Operation<Boolean> original) {
        // Ice, accumulation and natural terrain keep their existing placement rules.
        if (!SlabAnchorAttachment.FROZEN_DY_ENABLED || !state.is(Blocks.SNOW)
                || state.getValue(SnowLayerBlock.LAYERS) != 1 || !level.getBlockState(pos).isAir()) {
            return original.call(level, pos, state);
        }
        double dy = SlabAnchorAttachment.storedPlacementDy(level, pos.below());
        if (!Double.isFinite(dy) || dy == 0.0) {
            return original.call(level, pos, state);
        }
        // Terrain Slabs positions snow on a bottom slab by a fixed half step. That cannot
        // reach an already shifted slab. Leave just that unsupported air cell empty.
        if (CompatHooks.terrainSlabsHandlesObjectOffsetAt(level, pos, state)) {
            return false;
        }
        boolean placed = original.call(level, pos, state);
        if (placed && level.getBlockState(pos).is(Blocks.SNOW)) {
            SlabAnchorAttachment.writePlacementDy(level, pos, dy);
        }
        return placed;
    }
}
