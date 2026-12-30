package com.slabbed.client;

import com.slabbed.Slabbed;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.network.PlacementRulesPayload;
import com.slabbed.network.SlabStackingSettingPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.InvocationTargetException;

public final class SlabbedClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PlacementDyPredictionJournal.init();
        PersonalPlacementClient.init();
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
                com.slabbed.network.PlacementDyCorrectionPayload.TYPE,
                (payload, context) -> {
                    com.slabbed.network.PlacementDyPredictionBridge.traceCorrectionWire(
                            "RECEIVE", payload.signature());
                    PlacementDyPredictionJournal.onCorrection(context.client().level, payload);
                });
        initRuntimeDiagnostics("logInspectSessionStart", "inspect diagnostics",
                Boolean.getBoolean("slabbed.inspect") || Boolean.getBoolean("slabbed.b2.live.trace"));
        SlabbedModelLoadingPlugin.init();
        SlabAnchorClientSync.init();
        ClientPlayNetworking.registerGlobalReceiver(PlacementRulesPayload.TYPE, (payload, context) -> {
            if (!context.client().hasSingleplayerServer()) SlabbedConfig.setRemote(payload.rules(), true);
        });
        initRuntimeDiagnostics("initBsFbLiveTraceClient", "BS/FB live trace client",
                Boolean.getBoolean("slabbed.bsfb.live.trace"));
        initDyFingerprintDump();
        BetaNoticeClient.init();
        IssueReportClient.init();
        FrozenDyModeClient.init();
        ClientPlayConnectionEvents.INIT.register((handler, client) ->
                SlabbedConfig.setRemote(client.hasSingleplayerServer() ? null : SlabbedConfig.defaults(), false));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                SlabbedConfig.setRemote(null, false));
        ClientPlayNetworking.registerGlobalReceiver(SlabStackingSettingPayload.TYPE, (payload, context) -> {
            if (!context.client().hasSingleplayerServer()) {
                SlabbedConfig.setRemote(SlabbedConfig.defaults().withAutomaticSlabStacking(payload.enabled()), false);
            }
        });
        // Ships in EVERY jar, default off — the standing debug-tooling rule, under the maintainer's
        // 2026-08-07 reading that the command must be INVOCABLE on a shipped jar rather than merely
        // present as bytes. Unconditional on purpose: no isDevelopmentEnvironment() guard and no
        // reflective hook, because either one is exactly how /slabdy and /slabdev came to be
        // unreachable on this line. Cost is two Brigadier trees built once at client init; the
        // commands install no tick hook, no HUD element and no world-save writer, and touch nothing
        // until someone types them. The /slabrig family does NOT follow them out of the gate — it
        // stays dev-gated in Slabbed.initDevFeatures and excluded from the release artifacts.
        SlabbedDebugCommands.register();
        // Two UNBOUND key mappings for the manual height nudge. Registered here, not lazily: Fabric's
        // key-mapping registry refuses once the options object exists, so a deferred registration is a
        // hard startup exception. Same shipped-default-off shape as the commands above: the tick body
        // returns on an unbound-pair check before it touches the crosshair, the level or the network.
        ManualDyKeybind.init();
    }

    private static void initDyFingerprintDump() {
        // Tier-2 client dy-fingerprint dump (RELEASE_SANITY_CHECKLIST §3); dev-only, excluded from the jar.
        if (!FabricLoader.getInstance().isDevelopmentEnvironment()) {
            return;
        }
        invokeStaticInit("com.slabbed.client.DyFingerprintDump", "dy fingerprint dump");
    }

    private static void initRuntimeDiagnostics(String methodName, String label, boolean enabled) {
        if (!enabled) {
            return;
        }
        invokeStaticNoArg("com.slabbed.util.RuntimeDiagnostics", methodName, label);
    }

    // The ScreenshotCaptureService and GapFillerOverlay reflective hooks were removed by the
    // release-allowlist ruling: both target classes are compile-excluded from the client source set
    // on this line (build.gradle sourceSets.client excludes), so Class.forName could NEVER succeed —
    // the hooks were permanently dangling and only logged a warning. GapFillerOverlay's removal also
    // lets SlabbedClientFlags (whose only member fed that hook) leave the release artifacts without
    // stranding a getstatic on a missing class.

    private static void invokeStaticInit(String className, String label) {
        invokeStaticNoArg(className, "init", label);
    }

    private static void invokeStaticNoArg(String className, String methodName, String label) {
        try {
            Class<?> hookClass = Class.forName(className);
            hookClass.getMethod(methodName).invoke(null);
        } catch (ClassNotFoundException e) {
            Slabbed.LOGGER.warn("{} is unavailable in this environment", label);
        } catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException | LinkageError e) {
            Slabbed.LOGGER.warn("Failed to initialize {}", label, e);
        }
    }
}
