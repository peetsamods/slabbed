package com.slabbed.client;

import com.slabbed.config.SlabbedConfig;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.common.MinecraftForge;

public final class SlabbedClient {
    private SlabbedClient() {
    }

    public static void init(IEventBus modEventBus) {
        SlabbedModelLoadingPlugin.init(modEventBus);
        SlabAnchorClientSync.init(MinecraftForge.EVENT_BUS);
        SlabPlacementHeightClientSync.init(MinecraftForge.EVENT_BUS);
        DeepDyConsentClientSync.init(MinecraftForge.EVENT_BUS);
        ManualDyKeybind.init(modEventBus, MinecraftForge.EVENT_BUS);
        IssueReportClient.init(MinecraftForge.EVENT_BUS);
        MinecraftForge.EVENT_BUS.addListener(SlabbedClient::onJoin);
        MinecraftForge.EVENT_BUS.addListener(SlabbedClient::onLeave);
    }

    private static void onJoin(ClientPlayerNetworkEvent.LoggingIn event) {
        if (event.getConnection().isMemoryConnection()) {
            SlabbedConfig.setRemote(null, false);
        } else if (!SlabbedConfig.receivedServerRules()) {
            SlabbedConfig.setRemote(SlabbedConfig.defaults(), false);
        }
    }

    private static void onLeave(ClientPlayerNetworkEvent.LoggingOut event) {
        SlabbedConfig.setRemote(null, false);
    }
}
