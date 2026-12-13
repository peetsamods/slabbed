package com.slabbed.client;

import net.minecraft.client.util.InputUtil;
import com.slabbed.network.ManualDyAdjustPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;

/**
 * Two key mappings, both UNBOUND by default, that ask the server to step the aimed block's stored
 * height by one half-step.
 *
 * <p><b>Two mappings, not one key plus a sneak modifier.</b> {@code KeyBinding} carries no modifier
 * concept on this line, so a modifier would be invisible in the Controls screen and unrebindable; and
 * sneak is held continuously while building, so a single key would silently invert itself for as long
 * as a player is crouched on a scaffold — the worst failure mode for a tool whose whole job is precise
 * height. Two rows are discoverable, independently rebindable, and independently leave-able unbound.
 *
 * <p><b>Inert until bound and pressed.</b> The tick body's first act is the unbound check, then two
 * click drains; with nothing bound it returns before reading the crosshair, the level or the network.
 * Vanilla only feeds key clicks while no screen is open, so clicks cannot pool behind chat and burst
 * on close; the screen check below is belt-and-braces.
 *
 * <p>Ships in every jar, default off — the standing debug-tooling rule's shape: registered
 * unconditionally from {@link SlabbedClient} with no development-environment guard and no reflection,
 * because either one is exactly how the shipped debug commands came to be unreachable on this line.
 */
public final class ManualDyKeybind {

    private static final String CATEGORY = "key.category.slabbed.slabbed";

    private static KeyBinding lower;
    private static KeyBinding raise;

    private ManualDyKeybind() {
    }

    /**
     * MUST be called from the client entrypoint: Fabric's key-mapping registry refuses once the game's
     * options object exists, so this cannot be deferred to the first tick.
     */
    public static void init() {
        // Read Minecraft's unmapped key, since the numeric value is version-specific.
        lower = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.slabbed.manual_dy_lower",
                InputUtil.UNKNOWN_KEY.getCategory(),
                InputUtil.UNKNOWN_KEY.getCode(),
                CATEGORY));
        raise = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.slabbed.manual_dy_raise",
                InputUtil.UNKNOWN_KEY.getCategory(),
                InputUtil.UNKNOWN_KEY.getCode(),
                CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(ManualDyKeybind::tick);
    }

    static net.minecraft.text.Text binding(boolean up) {
        KeyBinding mapping = up ? raise : lower;
        return mapping == null || mapping.isUnbound()
                ? net.minecraft.text.Text.translatable("slabbed.settings.unbound")
                : mapping.getBoundKeyLocalizedText();
    }

    private static void tick(MinecraftClient client) {
        if (lower == null || raise == null) {
            return;
        }
        if (lower.isUnbound() && raise.isUnbound()) {
            return;                                  // nothing bound: the whole feature is dead weight
        }
        boolean lowerFired = drain(lower);
        boolean raiseFired = drain(raise);
        // Both in one tick cancel. Sending both would make the server answer the second with a
        // rate-limit message for two distinct, deliberate keypresses.
        if (lowerFired == raiseFired) {
            return;
        }
        if (client == null || client.world == null || client.player == null
                || client.currentScreen != null || !ClientPlayNetworking.canSend(ManualDyAdjustPayload.CHANNEL)) {
            return;
        }
        HitResult hit = client.crosshairTarget;
        if (hit == null || hit.getType() != HitResult.Type.BLOCK || !(hit instanceof BlockHitResult blockHit)) {
            return;
        }
        BlockPos pos = blockHit.getBlockPos();
        BlockState state = client.world.getBlockState(pos);
        if (state.isAir()) {
            return;
        }
        var buffer = PacketByteBufs.create();
        new ManualDyAdjustPayload(pos.asLong(), (byte) (lowerFired ? -1 : 1), Block.getRawIdFromState(state))
                .write(buffer);
        ClientPlayNetworking.send(ManualDyAdjustPayload.CHANNEL, buffer);
    }

    /** Rising edges only, and drain the whole queue so a held key cannot bank steps. */
    private static boolean drain(KeyBinding mapping) {
        boolean fired = false;
        while (mapping.wasPressed()) {
            fired = true;
        }
        return fired;
    }
}
