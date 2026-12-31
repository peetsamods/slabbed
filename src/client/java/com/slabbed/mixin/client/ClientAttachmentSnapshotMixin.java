package com.slabbed.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slabbed.client.SlabAnchorClientSync;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.fabricmc.fabric.impl.attachment.sync.AttachmentChange", remap = false)
public abstract class ClientAttachmentSnapshotMixin {
    // Validate where the resolved client chunk is available, before the attachment or any listener sees it.
    @WrapOperation(method = "tryApply", at = @At(value = "INVOKE", target =
            "Lnet/fabricmc/fabric/api/attachment/v1/AttachmentTarget;setAttached(Lnet/fabricmc/fabric/api/attachment/v1/AttachmentType;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object slabbed$validateSnapshot(AttachmentTarget target, AttachmentType<?> type, Object value,
                                              Operation<Object> original) {
        if (target instanceof LevelChunk chunk && chunk.getLevel() instanceof ClientLevel
                && !SlabAnchorClientSync.isSyncedSnapshotValid(chunk, type, value)) {
            return target.getAttached(type);
        }
        return original.call(target, type, value);
    }
}
