package com.slabbed.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.slabbed.anchor.SlabPlacementHeightAttachment;
import com.slabbed.config.SlabbedConfig;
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

@Mixin(BucketItem.class)
public abstract class BucketVisibleTargetMixin {
    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/BucketItem;getPlayerPOVHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/ClipContext$Fluid;)Lnet/minecraft/world/phys/BlockHitResult;"))
    private BlockHitResult slabbed$pickVisibleBucketTarget(Level level, Player player, ClipContext.Fluid fluid,
                                                          Operation<BlockHitResult> original) {
        BlockHitResult vanilla = original.call(level, player, fluid);
        Vec3 eye = player.getEyePosition();
        BlockHitResult visible = SlabbedOffsetRaycast.raycast(level, eye, vanilla.getLocation(), CollisionContext.of(player));
        if (visible.getType() == HitResult.Type.BLOCK
                && Double.isFinite(SlabPlacementHeightAttachment.storedOffset(level, visible.getBlockPos()))
                && eye.distanceToSqr(visible.getLocation()) < eye.distanceToSqr(vanilla.getLocation())) {
            return visible;
        }
        return vanilla;
    }

    /** Use the same water target for the placement and the advancement. */
    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/BucketItem;canBlockContainFluid(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean slabbed$chooseAdjacentWaterCell(BucketItem bucket, Player player, Level level, BlockPos clicked,
            BlockState state, Operation<Boolean> original, @Local(index = 4) ItemStack stack, @Local(index = 5) BlockHitResult hit) {
        if (!original.call(bucket, player, level, clicked, state)) {
            return false;
        }
        if (!stack.is(Items.WATER_BUCKET) || !SlabbedConfig.effective(level).pourAbove()
                || hit.getDirection() != Direction.UP || !state.hasProperty(SlabBlock.TYPE)
                || state.getValue(SlabBlock.TYPE) != SlabType.TOP
                || SlabSupport.getYOffset(level, clicked, state) != 0.0d) {
            return true;
        }
        BlockPos below = clicked.below();
        BlockState support = level.getBlockState(below);
        if (!support.isFaceSturdy(level, below, Direction.UP)
                || SlabSupport.getYOffset(level, below, support) != 0.0d) {
            return true;
        }
        BlockPos above = clicked.above();
        return level.isOutsideBuildHeight(above) || !level.getWorldBorder().isWithinBounds(above)
                || !level.getBlockState(above).canBeReplaced(Fluids.WATER);
    }
}
