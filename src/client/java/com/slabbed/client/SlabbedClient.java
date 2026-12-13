package com.slabbed.client;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

public final class SlabbedClient {
    private SlabbedClient() {
    }

    public static void init(IEventBus modEventBus) {
        SlabbedModelLoadingPlugin.init(modEventBus);
        SlabAnchorClientSync.init(NeoForge.EVENT_BUS);
        SlabPlacementHeightClientSync.init(NeoForge.EVENT_BUS);
        DeepDyConsentClientSync.init(NeoForge.EVENT_BUS);
        ManualDyKeybind.init(modEventBus, NeoForge.EVENT_BUS);
        IssueReportClient.init(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) ->
                com.slabbed.config.SlabbedConfig.setRemote(null, false));
    }
}
