package com.slabbed.network;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** The server's placement setting, so the client predicts the same new slab heights. */
public record SlabStackingSettingPayload(boolean enabled) implements CustomPayload {
    public static final Id<SlabStackingSettingPayload> TYPE =
            new Id<>(Identifier.of("slabbed", "slab_stacking_setting"));
    public static final PacketCodec<RegistryByteBuf, SlabStackingSettingPayload> CODEC =
            PacketCodec.tuple(PacketCodecs.BOOLEAN, SlabStackingSettingPayload::enabled,
                    SlabStackingSettingPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return TYPE;
    }
}
