package com.slabbed.client;

import com.slabbed.config.SlabbedConfig;
import com.slabbed.network.PlacementRulesPayload;
import com.slabbed.network.SlabStackingSettingPayload;
import com.slabbed.network.FrozenDyModePayload;
import com.slabbed.network.PlacementDyCorrectionPayload;
import com.slabbed.network.PlacementDyPredictionBridge;
import net.minecraft.client.Minecraft;

/** Client-side payload receivers (invoked on the client main thread by the network layer). */
public final class SlabbedClientReceivers {
    private SlabbedClientReceivers() {
    }

    public static void onCorrection(PlacementDyCorrectionPayload payload) {
        PlacementDyPredictionBridge.traceCorrectionWire("RECEIVE", payload.signature());
        PlacementDyPredictionJournal.onCorrection(Minecraft.getInstance().level, payload);
    }

    public static void onPlacementRules(PlacementRulesPayload payload) {
        if (Minecraft.getInstance().getSingleplayerServer() == null) {
            SlabbedConfig.setRemote(payload.rules(), true);
        }
    }

    public static void onStackingSetting(SlabStackingSettingPayload payload) {
        if (Minecraft.getInstance().getSingleplayerServer() == null && !SlabbedConfig.receivedServerRules()) {
            SlabbedConfig.setRemote(SlabbedConfig.defaults().withAutomaticSlabStacking(payload.enabled()), false);
        }
    }

    public static void onFrozenDyMode(FrozenDyModePayload payload) {
        FrozenDyModeClient.onPayload(payload);
    }
}
