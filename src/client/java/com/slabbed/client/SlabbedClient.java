package com.slabbed.client;

import com.slabbed.Slabbed;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.network.PlacementRulesPayload;
import com.slabbed.network.SlabStackingSettingPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import com.slabbed.util.RuntimeDiagnostics;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.text.Text;

import java.lang.reflect.InvocationTargetException;

public final class SlabbedClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        RuntimeDiagnostics.logInspectSessionStart();
        SlabbedModelLoadingPlugin.init();
        SlabAnchorClientSync.init();
        PlacementDyPredictionClient.init();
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
        RuntimeDiagnostics.initBsFbLiveTraceClient();
        initGapFillerOverlay();
        initTargetDyOverlay();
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

    private static void initTargetDyOverlay() {
        TargetDyOverlay.init();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommandManager.literal("slabdy")
                        .executes(context -> {
                            boolean enabled = TargetDyOverlay.toggle();
                            context.getSource().sendFeedback(Text.literal(
                                    "[slabbed] target dy overlay " + (enabled ? "ON" : "OFF")));
                            return 1;
                        })));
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
