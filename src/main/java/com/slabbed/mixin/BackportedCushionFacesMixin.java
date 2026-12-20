package com.slabbed.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.slabbed.util.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Face visibility uses the drawn support without changing cushion placement or survival. */
@Pseudo
@Mixin(targets = "dev.BloodyDreamsWork.backport.content.CushionEntity", remap = false)
public abstract class BackportedCushionFacesMixin {
    @ModifyExpressionValue(method = "coveredAt", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/state/BlockState;getOcclusionShape()Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape slabbed$useDrawnOcclusion(VoxelShape shape, @Local BlockPos pos, @Local BlockState state) {
        if (shape.isEmpty()) return shape;
        var level = ((Entity) (Object) this).level();
        double dy = SlabSupport.getYOffset(level, pos, state);
        return dy == 0.0d ? shape : shape.move(0.0d, dy, 0.0d);
    }

    @ModifyExpressionValue(method = "restsOnSurface", at = @At(value = "INVOKE", target =
            "Ldev/BloodyDreamsWork/backport/content/CushionEntity;surfaceTop("
                    + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)D"))
    private double slabbed$useDrawnSurfaceForBottomFace(double top, @Local BlockPos pos) {
        var level = ((Entity) (Object) this).level();
        BlockState state = level.getBlockState(pos);
        double dy = SlabSupport.getYOffset(level, pos, state);
        if (dy == 0.0d) return top;
        // The backport's outline fallback already uses the drawn shape. A collision shape can
        // arrive shifted or unshifted via vanilla, so read its original bounds explicitly.
        VoxelShape collision = SlabSupport.unloweredCollisionShape(state, level, pos);
        return collision.isEmpty() ? top : collision.max(Direction.Axis.Y) + dy;
    }
}
