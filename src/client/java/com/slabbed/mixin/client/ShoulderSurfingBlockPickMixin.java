package com.slabbed.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slabbed.client.runtime.ShoulderSurfingBlockPick;
import com.slabbed.util.SlabbedOffsetRaycast;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Applies Slabbed geometry to the final shoulder-camera ray used by the crosshair. */
@Pseudo
@Mixin(targets = "com.github.exopandora.shouldersurfing.client.world.phys.ObjectPicker", remap = false)
public abstract class ShoulderSurfingBlockPickMixin {
    @WrapOperation(method = "pickBlocks", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;clip(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;"))
    private BlockHitResult slabbed$clipDrawnBlocks(Level level, ClipContext context, Operation<BlockHitResult> original) {
        if (ShoulderSurfingBlockPick.isDelegated()) {
            return SlabbedOffsetRaycast.raycastBlocks(level, context);
        }
        return original.call(level, context);
    }
}
