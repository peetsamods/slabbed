package com.slabbed.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.slabbed.util.SlabSupport;
import com.slabbed.util.SlabbedOffsetRaycast;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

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

    // BucketItem stores the clicked cell, its neighbor, and then the final placement cell.
    // Change the final cell so emptyContents and its placement bookkeeping agree.
    @ModifyVariable(method = "use", at = @At("STORE"), ordinal = 2, require = 1, allow = 1)
    private BlockPos slabbed$pourAboveTopSlab(BlockPos target,
            @Local(argsOnly = true) Level level, @Local(index = 4) ItemStack stack,
            @Local(index = 5) BlockHitResult hit, @Local(index = 9) BlockState slab) {
        if (!stack.is(Items.WATER_BUCKET) || !com.slabbed.config.SlabbedConfig.effective(level).pourAbove()
                || hit.isWorldBorderHit() || hit.getDirection() != Direction.UP
                || !target.equals(hit.getBlockPos()) || !slab.hasProperty(SlabBlock.TYPE)
                || slab.getValue(SlabBlock.TYPE) != SlabType.TOP
                || SlabSupport.getYOffset(level, target, slab) != 0.0d) {
            return target;
        }

        // A flush support directly below leaves exactly the lower half of the slab cell empty.
        BlockPos below = target.below();
        BlockState support = level.getBlockState(below);
        if (!support.isFaceSturdy(level, below, Direction.UP)
                || SlabSupport.getYOffset(level, below, support) != 0.0d) {
            return target;
        }

        BlockPos above = target.above();
        if (level.isOutsideBuildHeight(above) || !level.getWorldBorder().isWithinBounds(above)
                || !level.getBlockState(above).canBeReplaced(Fluids.WATER)) {
            return target;
        }
        return above;
    }
}
