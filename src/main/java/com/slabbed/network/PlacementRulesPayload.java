package com.slabbed.network;

import com.slabbed.Slabbed;
import com.slabbed.config.SlabbedConfig;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/** A server-owned placement snapshot, carried separately from stored chunk heights. */
public record PlacementRulesPayload(SlabbedConfig rules) {
    public static final Identifier CHANNEL = new Identifier(Slabbed.MOD_ID, "placement_rules");

    public static void send(ServerPlayerEntity player) {
        if (ServerPlayNetworking.canSend(player, CHANNEL)) {
            PacketByteBuf buffer = PacketByteBufs.create();
            new PlacementRulesPayload(SlabbedConfig.get()).write(buffer);
            ServerPlayNetworking.send(player, CHANNEL, buffer);
        }
    }

    public void write(PacketByteBuf buffer) {
        buffer.writeEnumConstant(rules.potSeat());
        buffer.writeBoolean(rules.automaticSlabStacking());
        buffer.writeBoolean(rules.lowerFullBlocks());
        buffer.writeBoolean(rules.mixedSlabs());
        buffer.writeBoolean(rules.pourAbove());
        buffer.writeBoolean(rules.onlySelected());
        buffer.writeVarInt(rules.selectedBlocks().size());
        rules.selectedBlocks().forEach(buffer::writeIdentifier);
    }

    public static PlacementRulesPayload read(PacketByteBuf buffer) {
        return new PlacementRulesPayload(new SlabbedConfig(buffer.readEnumConstant(SlabbedConfig.PotSeat.class),
                buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
                buffer.readBoolean(), readSelection(buffer)));
    }

    private static Set<Identifier> readSelection(PacketByteBuf buffer) {
        int count = buffer.readVarInt();
        if (count < 0 || count > SlabbedConfig.MAX_SELECTION) {
            throw new IllegalArgumentException("Invalid block count");
        }
        Set<Identifier> ids = new HashSet<>();
        for (int i = 0; i < count; i++) {
            ids.add(buffer.readIdentifier());
        }
        return ids;
    }
}
