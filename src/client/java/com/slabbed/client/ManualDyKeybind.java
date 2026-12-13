package com.slabbed.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.slabbed.network.ManualHeightAdjustment;
import com.slabbed.network.PlacementRulesPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;

final class ManualDyKeybind {
    private static final String CATEGORY = "key.category.slabbed.slabbed";
    private static final KeyMapping LOWER = new KeyMapping(
            "key.slabbed.manual_dy_lower", InputConstants.UNKNOWN.getValue(), CATEGORY);
    private static final KeyMapping RAISE = new KeyMapping(
            "key.slabbed.manual_dy_raise", InputConstants.UNKNOWN.getValue(), CATEGORY);

    private ManualDyKeybind() { }

    static void init(IEventBus modBus, IEventBus gameBus) {
        modBus.addListener(ManualDyKeybind::register);
        gameBus.addListener(ManualDyKeybind::tick);
    }

    private static void register(RegisterKeyMappingsEvent event) {
        event.register(LOWER);
        event.register(RAISE);
    }

    static Component binding(boolean raise) {
        KeyMapping key = raise ? RAISE : LOWER;
        return key.isUnbound() ? Component.translatable("slabbed.settings.unbound") : key.getTranslatedKeyMessage();
    }

    private static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || (LOWER.isUnbound() && RAISE.isUnbound())) {
            return;
        }
        boolean lower = consume(LOWER);
        boolean raise = consume(RAISE);
        Minecraft client = Minecraft.getInstance();
        if (lower == raise || client.screen != null || client.level == null
                || client.getConnection() == null
                || !PlacementRulesPayload.canAdjust(client.getConnection().getConnection())
                || !(client.hitResult instanceof BlockHitResult target)
                || target.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) {
            return;
        }
        var pos = target.getBlockPos();
        var state = client.level.getBlockState(pos);
        if (!state.isAir()) {
            PlacementRulesPayload.adjust(new ManualHeightAdjustment(pos, (byte) (raise ? 1 : -1), Block.getId(state)));
        }
    }

    private static boolean consume(KeyMapping mapping) {
        boolean pressed = false;
        while (mapping.consumeClick()) {
            pressed = true;
        }
        return pressed;
    }
}
