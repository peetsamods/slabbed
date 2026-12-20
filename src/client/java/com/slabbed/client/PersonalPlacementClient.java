package com.slabbed.client;

import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.network.PersonalPlacementPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

final class PersonalPlacementClient {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("slabbed-personal-placement.json");
    private static boolean preferred;
    private static boolean supported;

    private PersonalPlacementClient() { }

    static void init() {
        try {
            preferred = Files.isRegularFile(FILE) && Files.readString(FILE).strip().equals("true");
        } catch (IOException ignored) {
            preferred = false;
        }
        ClientPlayConnectionEvents.INIT.register((handler, client) -> reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        ClientPlayNetworking.registerGlobalReceiver(PersonalPlacementPayload.TYPE, (payload, context) -> {
            supported = !context.client().hasSingleplayerServer()
                    && SlabAnchorAttachment.FROZEN_DY_ENABLED
                    && ClientPlayNetworking.canSend(PersonalPlacementPayload.TYPE);
            if (supported && preferred != payload.vanilla()) sendPreference(preferred);
        });
    }

    private static void reset() {
        supported = false;
        PersonalPlacementPayload.setClientVanilla(false);
    }

    static boolean supported() { return supported; }

    static boolean preferred() { return preferred; }

    static boolean save(boolean vanilla) {
        if (!supported) return false;
        if (vanilla == preferred) return true;
        Path temporary = null;
        try {
            Files.createDirectories(FILE.getParent());
            temporary = Files.createTempFile(FILE.getParent(), "slabbed-personal-placement-", ".tmp");
            Files.writeString(temporary, Boolean.toString(vanilla) + "\n");
            Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException failure) {
            return false;
        } finally {
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
            }
        }
        preferred = vanilla;
        sendPreference(vanilla);
        return true;
    }

    private static void sendPreference(boolean vanilla) {
        ClientPlayNetworking.send(new PersonalPlacementPayload(vanilla));
        // The mode and later placement packets share one ordered play connection.
        PersonalPlacementPayload.setClientVanilla(vanilla);
    }
}
