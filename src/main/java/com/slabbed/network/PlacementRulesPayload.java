package com.slabbed.network;

import com.slabbed.config.SlabbedConfig;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** A snapshot for display and placement prediction. Only the server sends these rules. */
public record PlacementRulesPayload(SlabbedConfig rules) implements CustomPacketPayload {
    public static final Type<PlacementRulesPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath("slabbed", "placement_rules"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlacementRulesPayload> CODEC =
            StreamCodec.of(PlacementRulesPayload::write, PlacementRulesPayload::read);

    public static void send(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, TYPE)) {
            ServerPlayNetworking.send(player, new PlacementRulesPayload(SlabbedConfig.get()));
        } else if (ServerPlayNetworking.canSend(player, SlabStackingSettingPayload.TYPE)) {
            ServerPlayNetworking.send(player, new SlabStackingSettingPayload(SlabbedConfig.get().automaticSlabStacking()));
        }
    }

    private static void write(RegistryFriendlyByteBuf buf, PlacementRulesPayload payload) {
        var rules = payload.rules;
        buf.writeEnum(rules.potSeat());
        buf.writeBoolean(rules.automaticSlabStacking());
        buf.writeBoolean(rules.lowerFullBlocks());
        buf.writeBoolean(rules.mixedSlabs());
        buf.writeBoolean(rules.pourAbove());
        buf.writeBoolean(rules.onlySelected());
        buf.writeVarInt(rules.selectedBlocks().size());
        rules.selectedBlocks().forEach(buf::writeIdentifier);
    }

    private static PlacementRulesPayload read(RegistryFriendlyByteBuf buf) {
        return new PlacementRulesPayload(new SlabbedConfig(buf.readEnum(SlabbedConfig.PotSeat.class),
                buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(),
                buf.readBoolean(), readSelection(buf)));
    }

    private static java.util.Set<Identifier> readSelection(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > SlabbedConfig.MAX_SELECTION) throw new IllegalArgumentException("Invalid block count");
        var ids = new java.util.HashSet<Identifier>();
        for (int i = 0; i < count; i++) ids.add(buf.readIdentifier());
        return ids;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
