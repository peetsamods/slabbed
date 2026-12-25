package com.slabbed.mixin;

import com.slabbed.compat.terrainslabs.TerrainSlabsCompat;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep water-surface plants out of Terrain Slabs' ground-plant offset. */
@Pseudo
@Mixin(targets = "net.countered.terrainslabs.util.MixinHelper", remap = false)
public abstract class TerrainSlabsWaterSurfaceMixin {
    @Inject(method = "terrain_slabs$isStateValidOnTop(Lnet/minecraft/world/level/block/state/BlockState;)Z",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void slabbed$keepWaterSurfaceSeat(BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (TerrainSlabsCompat.usesWaterSurface(state)) {
            cir.setReturnValue(false);
        }
    }
}
