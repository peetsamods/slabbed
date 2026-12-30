package com.slabbed.network;

import com.slabbed.anchor.SlabAnchorAttachment;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Advertises personal placement on join and accepts a preference for the sending connection. */
public record PersonalPlacementPayload(boolean vanilla) implements CustomPacketPayload {
    public static final Type<PersonalPlacementPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("slabbed", "personal_placement"));
    private static final StreamCodec<RegistryFriendlyByteBuf, PersonalPlacementPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, PersonalPlacementPayload::vanilla,
                    PersonalPlacementPayload::new);

    private static boolean clientVanilla;

    public interface ConnectionState {
        boolean slabbed$vanillaPlacement();
        void slabbed$setVanillaPlacement(boolean vanilla);
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
        PayloadTypeRegistry.serverboundPlay().register(TYPE, CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (SlabAnchorAttachment.FROZEN_DY_ENABLED && ServerPlayNetworking.canSend(handler.player, TYPE)) {
                sender.sendPacket(new PersonalPlacementPayload(false));
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (SlabAnchorAttachment.FROZEN_DY_ENABLED && ServerPlayNetworking.canSend(player, TYPE)) {
                ((ConnectionState) player.connection).slabbed$setVanillaPlacement(payload.vanilla());
            }
        });
    }

    public static boolean usesVanilla(LivingEntity placer) {
        if (!SlabAnchorAttachment.FROZEN_DY_ENABLED || placer == null) return false;
        if (placer instanceof ServerPlayer player) {
            return player.connection instanceof ConnectionState state && state.slabbed$vanillaPlacement();
        }
        return placer instanceof Player && placer.level().isClientSide() && clientVanilla;
    }

    public static void setClientVanilla(boolean enabled) {
        clientVanilla = enabled;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
