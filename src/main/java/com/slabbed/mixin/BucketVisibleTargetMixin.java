package com.slabbed.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slabbed.util.SlabbedOffsetRaycast;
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
        BlockHitResult vanilla = original.call(level, player, fluid);
        if (!SlabbedOffsetRaycast.ENABLED || vanilla.isWorldBorderHit()) {
            return vanilla;
        }

        // The vanilla hit is the ray's limit, including when it ends at a fluid or misses.
        Vec3 eye = player.getEyePosition();
        BlockHitResult visibleBlock = SlabbedOffsetRaycast.raycast(
                level, eye, vanilla.getLocation(), CollisionContext.of(player));
        if (visibleBlock.getType() == HitResult.Type.BLOCK
                && eye.distanceToSqr(visibleBlock.getLocation()) < eye.distanceToSqr(vanilla.getLocation())) {
            return visibleBlock;
        }
        return vanilla;
    }
}
