package com.slabbed.network;

import com.slabbed.config.SlabbedConfig;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.server.network.ServerPlayerEntity;

/** A snapshot for display and placement prediction. Only the server sends these rules. */
public record PlacementRulesPayload(SlabbedConfig rules) implements CustomPayload {
    public static final Id<PlacementRulesPayload> TYPE = new Id<>(
            Identifier.of("slabbed", "placement_rules"));
    public static final PacketCodec<RegistryByteBuf, PlacementRulesPayload> CODEC =
            PacketCodec.ofStatic(PlacementRulesPayload::write, PlacementRulesPayload::read);

    public static void send(ServerPlayerEntity player) {
        if (ServerPlayNetworking.canSend(player, TYPE)) {
            ServerPlayNetworking.send(player, new PlacementRulesPayload(SlabbedConfig.get()));
        } else if (ServerPlayNetworking.canSend(player, SlabStackingSettingPayload.TYPE)) {
            ServerPlayNetworking.send(player, new SlabStackingSettingPayload(SlabbedConfig.get().automaticSlabStacking()));
        }
    }

    private static void write(RegistryByteBuf buf, PlacementRulesPayload payload) {
        var rules = payload.rules;
        buf.writeEnumConstant(rules.potSeat());
        buf.writeBoolean(rules.automaticSlabStacking());
        buf.writeBoolean(rules.lowerFullBlocks());
        buf.writeBoolean(rules.mixedSlabs());
        buf.writeBoolean(rules.pourAbove());
        buf.writeBoolean(rules.onlySelected());
        buf.writeVarInt(rules.selectedBlocks().size());
        rules.selectedBlocks().forEach(buf::writeIdentifier);
    }

    private static PlacementRulesPayload read(RegistryByteBuf buf) {
        return new PlacementRulesPayload(new SlabbedConfig(buf.readEnumConstant(SlabbedConfig.PotSeat.class),
                buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(),
                buf.readBoolean(), readSelection(buf)));
    }

    private static java.util.Set<Identifier> readSelection(RegistryByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > SlabbedConfig.MAX_SELECTION) throw new IllegalArgumentException("Invalid block count");
        var ids = new java.util.HashSet<Identifier>();
        for (int i = 0; i < count; i++) ids.add(buf.readIdentifier());
        return ids;
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return TYPE;
    }
}
