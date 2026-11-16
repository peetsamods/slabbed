package com.slabbed.gametest.mixin;

import com.slabbed.gametest.ServerInteractChunkGuardProbe;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Allocation-free read trap; inert outside the scoped test-owned target and thread. */
@Mixin(Level.class)
public abstract class ServerInteractWorldReadMixin {
    @ModifyVariable(method = "getBlockState", at = @At("HEAD"), argsOnly = true)
    private BlockPos slabbed$countPacketRead(BlockPos pos) {
        if (ServerInteractChunkGuardProbe.covers(this, pos)) {
            ServerInteractChunkGuardProbe.reads++;
            if (ServerInteractChunkGuardProbe.rejectReads) {
                throw new ServerInteractChunkGuardProbe.ReadAttempt();
            }
        }
        return pos;
    }
}
