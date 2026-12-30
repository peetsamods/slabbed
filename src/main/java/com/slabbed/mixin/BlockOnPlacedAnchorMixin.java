package com.slabbed.mixin;

import com.slabbed.network.PersonalPlacementPayload;
import com.slabbed.anchor.SlabAnchorAttachment;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records a persistent slab-anchor when an ordinary full block is placed directly on a
 * bottom slab or lowered full-block slab chain. Server-side only;
 * {@link SlabAnchorAttachment#addAnchor} no-ops on client worlds and on positions
 * that do not satisfy the anchor qualifier.
 */
@Mixin(Block.class)
public abstract class BlockOnPlacedAnchorMixin {

    @Inject(method = "setPlacedBy", at = @At("HEAD"))
    private void slabbed$recordSlabAnchor(Level world, BlockPos pos, BlockState state,
                                          LivingEntity placer, ItemStack stack,
                                          CallbackInfo ci) {
        if (PersonalPlacementPayload.usesVanilla(placer)) return;
        SlabAnchorAttachment.addAnchor(world, pos, state);
        // FREEZE-ON-PLACE (LAW 1 (the placement law)): lock this placement's height so it never autonomously
        // pops afterwards — a lowered piece freezes its anchor (can't pop up when a source is
        // removed), and a flat structural piece records FROZEN_FLAT (a slab placed under/beside it
        // later can't pull it down). No-op for decorative followers and non-structural blocks.
        SlabAnchorAttachment.freezeLoweredOnPlace(world, pos, state);
        // C3 owns the sole initial placement-dy publication after every legacy marker author has
        // returned normally. Keep only the two compatibility marker authors at this seam.
    }
}
