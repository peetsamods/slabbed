package com.slabbed.mixin;

import com.slabbed.network.PersonalPlacementPayload;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.slabbed.placement.LandingResolver;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({StairBlock.class, TrapDoorBlock.class})
public abstract class SidePlacementHalfMixin {
    @ModifyExpressionValue(method = "getStateForPlacement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/context/BlockPlaceContext;getClickLocation()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 slabbed$measureHalfFromVisibleFace(Vec3 hit, BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        if (PersonalPlacementPayload.usesVanilla(context.getPlayer())
                || face.getAxis().isVertical() || context.replacingClickedOnBlock()) {
            return hit;
        }
        BlockPos owner = context.getClickedPos().relative(face.getOpposite());
        Level level = context.getLevel();
        double dy = LandingResolver.visibleOwnerDy(level, owner, level.getBlockState(owner));
        // Only the half-selection calculation reads this local Y. Placement keeps the physical hit.
        return dy == 0.0d ? hit : hit.add(0.0d, -dy, 0.0d);
    }
}
