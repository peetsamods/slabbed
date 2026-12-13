package com.slabbed.network;

import com.slabbed.config.SlabbedConfig;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** A snapshot for display and placement prediction. Only the server sends these rules. */
public record PlacementRulesPayload(SlabbedConfig rules) implements CustomPacketPayload {
    public static final Type<PlacementRulesPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("slabbed", "placement_rules"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlacementRulesPayload> CODEC =
            StreamCodec.of(PlacementRulesPayload::write, PlacementRulesPayload::read);

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) -> {
            var registrar = event.registrar("1").optional();
            registrar.playToClient(TYPE, CODEC, (payload, context) -> {
                if (!context.connection().isMemoryConnection()) {
                    SlabbedConfig.setRemote(payload.rules(), true);
                }
            });
            registrar.playToServer(ManualHeightAdjustment.TYPE, ManualHeightAdjustment.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) payload.reply(player);
            });
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) send(player);
        });
    }

    public static void send(ServerPlayer player) {
        if (!player.connection.getConnection().isMemoryConnection() && player.connection.hasChannel(TYPE.id())) {
            PacketDistributor.sendToPlayer(player, new PlacementRulesPayload(SlabbedConfig.get()));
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
        rules.selectedBlocks().forEach(buf::writeResourceLocation);
    }

    private static PlacementRulesPayload read(RegistryFriendlyByteBuf buf) {
        return new PlacementRulesPayload(new SlabbedConfig(buf.readEnum(SlabbedConfig.PotSeat.class),
                buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(),
                buf.readBoolean(), readSelection(buf)));
    }

    private static java.util.Set<ResourceLocation> readSelection(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > SlabbedConfig.MAX_SELECTION) throw new IllegalArgumentException("Invalid block count");
        var ids = new java.util.HashSet<ResourceLocation>();
        for (int i = 0; i < count; i++) ids.add(buf.readResourceLocation());
        return ids;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
