package com.slabbed;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.network.PlacementRulesPayload;
import com.slabbed.network.SlabStackingSettingPayload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationTargetException;

public class Slabbed implements ModInitializer {
    public static final String MOD_ID = "slabbed";
    public static final Logger LOGGER = LoggerFactory.getLogger(Slabbed.class);

    @Override
    public void onInitialize() {
        LOGGER.info("Slabbed initialized");
        SlabbedConfig.init();
        PayloadTypeRegistry.playC2S().register(com.slabbed.network.ManualDyAdjustPayload.TYPE,
                com.slabbed.network.ManualDyAdjustPayload.CODEC);
        com.slabbed.network.ManualDyAdjustServer.registerReceiver();
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> com.slabbed.network.ManualDyAdjustServer.clearPlayer(handler.player));
        com.slabbed.mixed.MixedSlabs.register();
        PayloadTypeRegistry.playS2C().register(SlabStackingSettingPayload.TYPE, SlabStackingSettingPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PlacementRulesPayload.TYPE, PlacementRulesPayload.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> PlacementRulesPayload.send(handler.player));
        com.slabbed.anchor.SlabAnchorAttachment.register();
        if (FabricLoader.getInstance().isDevelopmentEnvironment()) {
            initDevFeatures();
        }
    }

    private static void initDevFeatures() {
        registerDevHook("com.slabbed.dev.SlabbedDevCommands", "register");
        registerDevHook("com.slabbed.dev.SlabbedLab", "register");
    }

    private static void registerDevHook(String className, String methodName) {
        try {
            Class<?> hookClass = Class.forName(className);
            hookClass.getMethod(methodName).invoke(null);
        } catch (ClassNotFoundException e) {
            LOGGER.warn("Dev hook {} is unavailable in this environment", className);
        } catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException | LinkageError e) {
            LOGGER.warn("Failed to initialize dev hook {}", className, e);
        }
    }
}
