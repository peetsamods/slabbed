package com.slabbed.mixin.client;

import com.slabbed.client.ClientDy;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Breaking particles above a lowered body sample its vacated band as open space. */
@Mixin(Particle.class)
public abstract class TerrainParticleLightProbeMixin {
    @Shadow @Final protected ClientLevel level;

    @Redirect(method = "getLightCoords", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;containing(DDD)Lnet/minecraft/core/BlockPos;"))
    private BlockPos slabbed$terrainLightProbe(double x, double y, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        if (!((Object) this instanceof TerrainParticle)) return pos;
        return ClientDy.lightProbeAboveLoweredBlocks(level, pos, y);
    }
}
