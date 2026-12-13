package com.slabbed.client;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.IEventBus;
import com.mojang.blaze3d.platform.InputConstants;
import com.slabbed.network.ManualDyAdjustPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Two key mappings, both UNBOUND by default, that ask the server to step the aimed block's stored
 * height by one half-step.
 *
 * <p><b>Two mappings, not one key plus a sneak modifier.</b> {@code KeyMapping} carries no modifier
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

    private static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath("slabbed", "slabbed"));

    private static KeyMapping lower;
    private static KeyMapping raise;

    private ManualDyKeybind() {
    }

    /**
     * MUST be called from the client entrypoint: Fabric's key-mapping registry refuses once the game's
     * options object exists, so this cannot be deferred to the first tick.
     */
    public static void init(IEventBus modEventBus) {
        modEventBus.addListener((RegisterKeyMappingsEvent event) -> {
            event.registerCategory(CATEGORY);
            // Unbound means InputConstants.UNKNOWN: its type AND value are read from the constant, never
            // written as literals. The keyboard type's own name differs between game versions this jar
            // serves (26.2 KEYSYM, 26.3 KEYBOARD) and the unbound value is not -1 on every line.
            lower = new KeyMapping(
                    "key.slabbed.manual_dy_lower",
                    InputConstants.UNKNOWN.getType(),
                    InputConstants.UNKNOWN.getValue(),
                    CATEGORY);
            raise = new KeyMapping(
                    "key.slabbed.manual_dy_raise",
                    InputConstants.UNKNOWN.getType(),
                    InputConstants.UNKNOWN.getValue(),
                    CATEGORY);

            event.register(lower);
            event.register(raise);
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick(Minecraft.getInstance()));
    }

    static net.minecraft.network.chat.Component binding(boolean up) {
        KeyMapping mapping = up ? raise : lower;
        return mapping == null || mapping.isUnbound()
                ? net.minecraft.network.chat.Component.translatable("slabbed.settings.unbound")
                : mapping.getTranslatedKeyMessage();
    }

    private static void tick(Minecraft client) {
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
        if (client == null || client.level == null || client.player == null
                || client.gui.screen() != null) {
            return;
        }
        HitResult hit = client.hitResult;
        if (hit == null || hit.getType() != HitResult.Type.BLOCK || !(hit instanceof BlockHitResult blockHit)) {
            return;
        }
        BlockPos pos = blockHit.getBlockPos();
        BlockState state = client.level.getBlockState(pos);
        if (state.isAir()) {
            return;
        }
        SlabbedClientNetwork.send(new ManualDyAdjustPayload(
                pos.asLong(), (byte) (lowerFired ? -1 : 1), Block.getId(state)));
    }

    /** Rising edges only, and drain the whole queue so a held key cannot bank steps. */
    private static boolean drain(KeyMapping mapping) {
        boolean fired = false;
        while (mapping.consumeClick()) {
            fired = true;
        }
        return fired;
    }
}
