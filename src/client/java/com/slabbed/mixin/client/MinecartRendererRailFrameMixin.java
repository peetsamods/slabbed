package com.slabbed.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.slabbed.util.MinecartRailFrame;
import com.slabbed.util.RailSlopeProfile;
import net.minecraft.client.renderer.entity.AbstractMinecartRenderer;
import net.minecraft.client.renderer.entity.state.MinecartRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Rail snapping and slope tilt follow a cart down onto the rail it is drawn on (maintainer ruling,
 * 2026-09-06).
 *
 * <p>The default minecart's render state does its OWN rail-cell derivation from the lerped physical
 * render position, not through the cart's Y accessor: it feeds that position into
 * {@code getPos}/{@code getPosOffs}, which resolve a rail cell and return null when there is none.
 * For a cart seated below its rail those calls answer null, and the renderer's null guard then
 * drops the lateral rail snap AND the slope tilt entirely — the cart would sit at the right height
 * but off-centre through curves and flat on slopes.
 *
 * <p>INVARIANT: convert at the CALL SITES only. {@code getPos} and {@code getPosOffs} must stay
 * unconverted internally — the server solver already hands them a logical Y, and a conversion inside
 * them would double-apply the seat. Each result is converted with the seat the rail is drawn at AT
 * THAT POINT ({@code MinecartRailFrame.toPhysicalAt}), so the front and back probes land on the
 * drawn slope and the cart tilts along a fitted rail (maintainer ruling, 2026-09-28).
 *
 * <p>The synced seat belongs to the latest cart position. An interpolated position can still be
 * over the preceding lowered rail, so all three probes share a check for that rail when the
 * ordinary lookup misses.
 */
@Mixin(AbstractMinecartRenderer.class)
public abstract class MinecartRendererRailFrameMixin {

    private static final String OLD_EXTRACT_STATE = "oldExtractState(Lnet/minecraft/world/entity/vehicle/minecart/AbstractMinecart;"
            + "Lnet/minecraft/world/entity/vehicle/minecart/OldMinecartBehavior;"
            + "Lnet/minecraft/client/renderer/entity/state/MinecartRenderState;F)V";

    @ModifyExpressionValue(method = OLD_EXTRACT_STATE, require = 1, allow = 1,
            at = @At(value = "FIELD",
                    target = "Lnet/minecraft/client/renderer/entity/state/MinecartRenderState;y:D"))
    private static double slabbed$railRenderProbeY(double physicalY,
            @Local(argsOnly = true) AbstractMinecart cart,
            @Local(argsOnly = true) MinecartRenderState state) {
        double dy = MinecartRailFrame.dyOf(cart);
        double logicalY = physicalY - dy;
        if (dy == 0.0d) {
            return logicalY;
        }
        Level level = cart.level();
        if (MinecartRailFrame.railCellAt(level, state.x, logicalY, state.z) != null) {
            return logicalY;
        }

        BlockPos rail = BlockPos.containing(state.x, logicalY, state.z).above();
        BlockState railState = level.getBlockState(rail);
        if (!RailSlopeProfile.isRail(railState)) {
            return logicalY;
        }
        double seat = MinecartRailFrame.seatOf(level, rail, railState);
        if (seat >= 0.0d) {
            return logicalY;
        }
        RailSlopeProfile.Profile profile = RailSlopeProfile.resolve(level, rail, railState);
        if (profile == null) {
            return logicalY;
        }
        double alongRail = profile.axis() == Direction.Axis.X ? state.x - rail.getX() : state.z - rail.getZ();
        double drawnCartY = rail.getY() + seat + profile.heightAt(alongRail) + 1.0d / 16.0d;
        // Only recover the straight lowered rail the interpolated cart is still riding.
        return Math.abs(physicalY - drawnCartY) <= 1.0d / 8.0d ? rail.getY() + 0.5d : logicalY;
    }

    @WrapOperation(
            method = OLD_EXTRACT_STATE,
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/vehicle/minecart/OldMinecartBehavior;"
                           + "getPos(DDD)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 slabbed$railSnapAtDrawnHeight(
            OldMinecartBehavior behavior, double x, double y, double z,
            Operation<Vec3> original,
            @Local(argsOnly = true) AbstractMinecart cart) {
        double dy = MinecartRailFrame.dyOf(cart);
        if (dy == 0.0d) {
            return original.call(behavior, x, y, z);
        }
        return MinecartRailFrame.toPhysicalAt(cart, cart.level(), original.call(behavior, x, y, z));
    }

    /** Two call sites — the front and back slope probes. One handler covers both; no ordinal. */
    @WrapOperation(
            method = OLD_EXTRACT_STATE,
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/vehicle/minecart/OldMinecartBehavior;"
                           + "getPosOffs(DDDD)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 slabbed$railProbeAtDrawnHeight(
            OldMinecartBehavior behavior, double x, double y, double z, double offs,
            Operation<Vec3> original,
            @Local(argsOnly = true) AbstractMinecart cart) {
        double dy = MinecartRailFrame.dyOf(cart);
        if (dy == 0.0d) {
            return original.call(behavior, x, y, z, offs);
        }
        return MinecartRailFrame.toPhysicalAt(cart, cart.level(), original.call(behavior, x, y, z, offs));
    }
}
