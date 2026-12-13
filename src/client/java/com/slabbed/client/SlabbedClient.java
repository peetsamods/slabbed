package com.slabbed.client;

import com.slabbed.Slabbed;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.network.PlacementRulesPayload;
import com.slabbed.network.SlabStackingSettingPayload;
import com.slabbed.util.SlabSupport;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.render.chunk.ChunkRendererRegion;

import java.lang.reflect.InvocationTargetException;

public final class SlabbedClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        SlabSupport.registerChunkRendererRegionDetector(view -> view instanceof ChunkRendererRegion);
        SlabbedModelLoadingPlugin.init();
        SlabDependentRemeshScheduler.init();
        SlabAnchorClientSync.init();
        SlabdyClientCommands.register();
        ClientPlayConnectionEvents.INIT.register((handler, client) ->
                SlabbedConfig.setRemote(client.getServer() == null ? SlabbedConfig.defaults() : null, false));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> SlabbedConfig.setRemote(null, false));
        ClientPlayNetworking.registerGlobalReceiver(PlacementRulesPayload.TYPE, (payload, context) -> {
            if (context.client().getServer() == null) SlabbedConfig.setRemote(payload.rules(), true);
        });
        ClientPlayNetworking.registerGlobalReceiver(SlabStackingSettingPayload.TYPE, (payload, context) -> {
            if (context.client().getServer() == null) {
                SlabbedConfig.setRemote(SlabbedConfig.defaults().withAutomaticSlabStacking(payload.enabled()), false);
            }
        });
        BetaNoticeClient.init();
        ManualDyKeybind.init();
        IssueReportClient.init();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            for (String command : new String[] {"slabbed", "slabdy"}) {
                dispatcher.register(ClientCommandManager.literal(command).then(ClientCommandManager.literal("settings")
                        .executes(context -> {
                            var client = context.getSource().getClient();
                            client.send(() -> client.setScreen(new SlabbedSettingsScreen(client.currentScreen)));
                            return 1;
                        })));
            }
        });
        initGapFillerOverlay();
        initScreenshotCaptureService();
    }

    private static void initGapFillerOverlay() {
        if (!SlabbedClientFlags.GAP_FILL) {
            return;
        }
        invokeStaticInit(
                "com.slabbed.client.GapFillerOverlay",
                "gap filler overlay");
    }

    private static void initScreenshotCaptureService() {
        if (!FabricLoader.getInstance().isDevelopmentEnvironment()) {
            return;
        }
        invokeStaticInit(
                "com.slabbed.client.ScreenshotCaptureService",
                "screenshot capture service");
    }

    private static void invokeStaticInit(String className, String label) {
        try {
            Class<?> hookClass = Class.forName(className);
            hookClass.getMethod("init").invoke(null);
        } catch (ClassNotFoundException e) {
            Slabbed.LOGGER.warn("{} is unavailable in this environment", label);
        } catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException | LinkageError e) {
            Slabbed.LOGGER.warn("Failed to initialize {}", label, e);
        }
    }
}
