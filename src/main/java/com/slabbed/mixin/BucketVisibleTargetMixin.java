package com.slabbed.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.util.SlabSupport;
import com.slabbed.util.SlabbedOffsetRaycast;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.FlowableFluid;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.BucketItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.objectweb.asm.Opcodes;

@Mixin(BucketItem.class)
public abstract class BucketVisibleTargetMixin {
    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/item/BucketItem;raycast(Lnet/minecraft/world/World;Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/world/RaycastContext$FluidHandling;)Lnet/minecraft/util/hit/BlockHitResult;"))
    private BlockHitResult slabbed$pickVisibleBucketTarget(World world, PlayerEntity player,
            RaycastContext.FluidHandling fluid, Operation<BlockHitResult> original) {
        BlockHitResult vanilla = original.call(world, player, fluid);
        Vec3d eye = player.getEyePos();
        BlockHitResult visible = SlabbedOffsetRaycast.raycast(world, eye, vanilla.getPos(), ShapeContext.of(player));
        if (visible.getType() == HitResult.Type.BLOCK
                && SlabAnchorAttachment.usesFrozenPlacementHeight(world, visible.getBlockPos())
                && eye.squaredDistanceTo(visible.getPos()) < eye.squaredDistanceTo(vanilla.getPos())) {
            return visible;
        }
        return vanilla;
    }

    // Vanilla's water comparison selects the clicked slab or its adjacent cell. Keep that
    // single decision so the actual placement and the advancement use the same position.
    @ModifyExpressionValue(method = "use", at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
            target = "Lnet/minecraft/fluid/Fluids;WATER:Lnet/minecraft/fluid/FlowableFluid;"), require = 1, allow = 1)
    private FlowableFluid slabbed$chooseAdjacentWaterCell(FlowableFluid water,
            @Local(argsOnly = true) World world, @Local ItemStack stack, @Local BlockHitResult hit,
            @Local BlockState slab) {
        BlockPos target = hit.getBlockPos();
        if (!stack.isOf(Items.WATER_BUCKET) || !SlabbedConfig.effective(world).pourAbove()
                || hit.getSide() != Direction.UP
                || !slab.contains(SlabBlock.TYPE) || slab.get(SlabBlock.TYPE) != SlabType.TOP
                || SlabSupport.getYOffset(world, target, slab) != 0.0d) {
            return water;
        }

        BlockPos below = target.down();
        BlockState support = world.getBlockState(below);
        if (!support.isSideSolidFullSquare(world, below, Direction.UP)
                || SlabSupport.getYOffset(world, below, support) != 0.0d) {
            return water;
        }

        BlockPos above = target.up();
        if (world.isOutOfHeightLimit(above) || !world.getWorldBorder().contains(above)
                || !world.getBlockState(above).canBucketPlace(Fluids.WATER)) {
            return water;
        }
        return Fluids.FLOWING_WATER;
    }
}
