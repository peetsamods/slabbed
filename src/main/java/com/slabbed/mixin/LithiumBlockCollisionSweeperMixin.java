package com.slabbed.mixin;

import com.slabbed.util.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Apply the same cell collision as vanilla's iterator when Lithium supplies the iterator. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.lithium.common.entity.movement.ChunkAwareBlockCollisionSweeper", remap = false)
public abstract class LithiumBlockCollisionSweeperMixin {

    @Redirect(
            method = "computeNext()Lnet/minecraft/world/phys/shapes/VoxelShape;",
            // A release without this call keeps Lithium's own collision path.
            require = 0,
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Lnet/minecraft/world/level/block/state/BlockState;getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape slabbed$resolveVisualCellCollision(
            BlockState state, BlockGetter getter, BlockPos pos, CollisionContext context
    ) {
        return SlabSupport.collisionShapeForBroadphaseCell(state, getter, pos, context);
    }
}
