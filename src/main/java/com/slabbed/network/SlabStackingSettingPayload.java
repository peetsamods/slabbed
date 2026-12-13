package com.slabbed.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The server's placement setting, so the client predicts the same new slab heights. */
public record SlabStackingSettingPayload(boolean enabled) implements CustomPacketPayload {
    public static final Type<SlabStackingSettingPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("slabbed", "slab_stacking_setting"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SlabStackingSettingPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, SlabStackingSettingPayload::enabled,
                    SlabStackingSettingPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
