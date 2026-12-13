package com.slabbed.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.slabbed.util.HangingSeatDyHolder;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * An item frame's remembered seat survives a save and reload.
 *
 * <p>The seat itself — minted once when the frame is hung, carried in entity data, applied to the
 * bounding box — lives in {@code HangingEntityRememberedSeatMixin}, shared with paintings. This
 * class persists it: {@code HangingEntity} declares no save-data hooks, so each hung class
 * writes and reads the number itself. A frame saved before the seat existed has no key and mints
 * from its wall once its data is restored and its chunks are ready, otherwise on a later server
 * tick (one-time migration).
 *
 * <p>The entity's real position stays at grid height (the box moves, the position does not);
 * moving it corrupts the derived grid cell and {@code survives()} judges the wrong support.
 */
@Mixin(ItemFrame.class)
public abstract class ItemFrameWysiwygMixin extends HangingEntity {

    @Unique
    private static final String SLABBED$HANG_DY_KEY = "slabbed:hang_dy";

    protected ItemFrameWysiwygMixin(EntityType<? extends HangingEntity> type, Level level) {
        super(type, level);
    }

    /**
     * Vertical frames test clearance and overlap at the same height as their visible box.
     * Keep the original box dimensions and the grid position used to find the support.
     */
    @ModifyReturnValue(method = "getPopBox()Lnet/minecraft/world/phys/AABB;", at = @At("RETURN"))
    private AABB slabbed$verticalFrameClearance(AABB box) {
        if (this.getDirection().getAxis() != Direction.Axis.Y) {
            return box;
        }
        double dy = ((HangingSeatDyHolder) this).slabbed$hangSeatDy();
        return dy == 0.0d ? box : box.move(0.0d, dy, 0.0d);
    }

    @Inject(method = "addAdditionalSaveData(Lnet/minecraft/world/level/storage/ValueOutput;)V", at = @At("TAIL"))
    private void slabbed$saveHangSeat(ValueOutput output, CallbackInfo ci) {
        HangingSeatDyHolder holder = (HangingSeatDyHolder) this;
        if (holder.slabbed$hasHangSeat()) {
            output.putDouble(SLABBED$HANG_DY_KEY, holder.slabbed$hangSeatDy());
        }
    }

    /** Vanilla re-lays the box while reading (direction); the seat arrives after, so lay it out again. */
    @Inject(method = "readAdditionalSaveData(Lnet/minecraft/world/level/storage/ValueInput;)V", at = @At("TAIL"))
    private void slabbed$loadHangSeat(ValueInput input, CallbackInfo ci) {
        double dy = input.getDoubleOr(SLABBED$HANG_DY_KEY, Double.NaN);
        if (Double.isFinite(dy)) {
            ((HangingSeatDyHolder) this).slabbed$restoreHangSeatDy(dy);
            this.recalculateBoundingBox();
        }
    }
}
