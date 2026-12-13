package com.slabbed.network;

import com.slabbed.Slabbed;
import com.slabbed.config.SlabbedConfig;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/** Settings snapshots use an optional channel independent of saved chunk heights. */
public record PlacementRulesPayload(SlabbedConfig rules) {
    private static final String PROTOCOL = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Slabbed.MOD_ID, "placement_rules"), () -> PROTOCOL,
            PlacementRulesPayload::accepts, PlacementRulesPayload::accepts);

    private static boolean accepts(String version) {
        return PROTOCOL.equals(version) || NetworkRegistry.ABSENT.version().equals(version)
                || NetworkRegistry.ACCEPTVANILLA.equals(version);
    }

    public static void register() {
        CHANNEL.messageBuilder(PlacementRulesPayload.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PlacementRulesPayload::write)
                .decoder(PlacementRulesPayload::read)
                .consumerMainThread(PlacementRulesPayload::receive)
                .add();
        CHANNEL.messageBuilder(ManualHeightAdjustment.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ManualHeightAdjustment::write)
                .decoder(ManualHeightAdjustment::read)
                .consumerMainThread((packet, context) -> {
                    ServerPlayer sender = context.get().getSender();
                    if (sender != null) {
                        packet.reply(sender);
                    }
                })
                .add();
        MinecraftForge.EVENT_BUS.addListener(PlacementRulesPayload::onJoin);
    }

    public static boolean canAdjust(net.minecraft.network.Connection connection) {
        return connection != null && CHANNEL.isRemotePresent(connection);
    }

    public static void adjust(ManualHeightAdjustment packet) {
        CHANNEL.sendToServer(packet);
    }

    private static void onJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            send(player);
        }
    }

    public static void send(ServerPlayer player) {
        var connection = player.connection.connection;
        if (!connection.isMemoryConnection() && CHANNEL.isRemotePresent(connection)) {
            CHANNEL.sendTo(new PlacementRulesPayload(SlabbedConfig.get()), connection, NetworkDirection.PLAY_TO_CLIENT);
        }
    }

    private static void receive(PlacementRulesPayload packet, Supplier<NetworkEvent.Context> context) {
        if (!context.get().getNetworkManager().isMemoryConnection()) {
            SlabbedConfig.setRemote(packet.rules(), true);
        }
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeEnum(rules.potSeat());
        buffer.writeBoolean(rules.automaticSlabStacking());
        buffer.writeBoolean(rules.lowerFullBlocks());
        buffer.writeBoolean(rules.mixedSlabs());
        buffer.writeBoolean(rules.pourAbove());
        buffer.writeBoolean(rules.onlySelected());
        buffer.writeVarInt(rules.selectedBlocks().size());
        rules.selectedBlocks().forEach(buffer::writeResourceLocation);
    }

    public static PlacementRulesPayload read(FriendlyByteBuf buffer) {
        return new PlacementRulesPayload(new SlabbedConfig(buffer.readEnum(SlabbedConfig.PotSeat.class),
                buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
                buffer.readBoolean(), readSelection(buffer)));
    }

    private static Set<ResourceLocation> readSelection(FriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        if (count < 0 || count > SlabbedConfig.MAX_SELECTION) {
            throw new IllegalArgumentException("Invalid block count");
        }
        Set<ResourceLocation> ids = new HashSet<>();
        for (int i = 0; i < count; i++) {
            ids.add(buffer.readResourceLocation());
        }
        return ids;
    }
}
