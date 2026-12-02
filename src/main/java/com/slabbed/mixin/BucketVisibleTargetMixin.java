package com.slabbed.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slabbed.util.SlabbedOffsetRaycast;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BucketItem.class)
public abstract class BucketVisibleTargetMixin {
    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/BucketItem;getPlayerPOVHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/ClipContext$Fluid;)Lnet/minecraft/world/phys/BlockHitResult;"))
    private BlockHitResult slabbed$pickVisibleBucketTarget(Level level, Player player,
            ClipContext.Fluid fluid, Operation<BlockHitResult> original) {
        if (!SlabbedOffsetRaycast.ENABLED) {
            return original.call(level, player, fluid);
        }

        Vec3 eye = player.getEyePosition();
        // Match the yaw and pitch vanilla sends through the bucket's interaction ray.
        Vec3 direction = Entity.calculateViewVector(player.getXRot(), player.getYRot());
        Vec3 end = eye.add(direction.scale(player.blockInteractionRange()));
        BlockHitResult visibleBlock = SlabbedOffsetRaycast.raycast(level, eye, end, CollisionContext.of(player));
        if (fluid == ClipContext.Fluid.NONE) {
            return visibleBlock;
        }

        // Keep vanilla's fluid hit unless the drawn block actually obstructs it.
        BlockHitResult vanilla = original.call(level, player, fluid);
        if (visibleBlock.getType() == HitResult.Type.BLOCK
                && (vanilla.getType() == HitResult.Type.MISS
                    || eye.distanceToSqr(visibleBlock.getLocation()) < eye.distanceToSqr(vanilla.getLocation()))) {
            return visibleBlock;
        }
        return vanilla;
    }
}
