package com.slabbed.client.runtime;

import com.slabbed.Slabbed;
import com.slabbed.mixin.CinematicMixinConfigPlugin;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Delegates a crosshair pick to Shoulder Surfing while its camera owns the view. */
public final class ShoulderSurfingBlockPick {
    private static final boolean SUPPORTED = CinematicMixinConfigPlugin.supportsShoulderSurfing();
    private static final ThreadLocal<Boolean> DELEGATED = new ThreadLocal<>();

    private ShoulderSurfingBlockPick() {
    }

    public static boolean isActive() {
        return SUPPORTED && CameraMode.isActive();
    }

    public static HitResult pick(Entity entity, double range, float tickProgress) {
        Boolean previous = DELEGATED.get();
        DELEGATED.set(true);
        try {
            return entity.pick(range, tickProgress, false);
        } finally {
            if (previous == null) DELEGATED.remove();
            else DELEGATED.set(previous);
        }
    }

    public static boolean isDelegated() {
        return Boolean.TRUE.equals(DELEGATED.get());
    }

    private static final class CameraMode {
        private static final MethodHandle ACTIVE = bind();

        private static MethodHandle bind() {
            try {
                Class<?> api = Class.forName("com.github.exopandora.shouldersurfing.api.client.IShoulderSurfing", false,
                        ShoulderSurfingBlockPick.class.getClassLoader());
                var lookup = MethodHandles.publicLookup();
                MethodHandle instance = lookup.findStatic(api, "getInstance", MethodType.methodType(api));
                MethodHandle mode = lookup.findVirtual(api, "isShoulderSurfing", MethodType.methodType(boolean.class));
                return MethodHandles.filterReturnValue(instance, mode);
            } catch (ReflectiveOperationException | LinkageError failure) {
                Slabbed.LOGGER.warn("Shoulder Surfing camera targeting adapter is unavailable", failure);
                return MethodHandles.constant(boolean.class, false);
            }
        }

        private static boolean isActive() {
            try {
                return (boolean) ACTIVE.invokeExact();
            } catch (RuntimeException | Error failure) {
                throw failure;
            } catch (Throwable failure) {
                throw new IllegalStateException("Shoulder Surfing camera mode query failed", failure);
            }
        }
    }
}
