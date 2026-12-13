package com.slabbed.network;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;

/**
 * Client request to step the stored placement height of ONE cell by a single half-step.
 *
 * <p>{@code stateId} is {@code Block.getId(BlockState)} for the block the player was aiming at when
 * the key fired. The server refuses the request when the cell no longer holds that state, so a
 * break-and-replace that races the packet cannot land a nudge on a block the player never aimed at —
 * the same drift class the prediction wire guards with its dimension check.
 *
 * <p>The step MAGNITUDE never travels: only a signed direction does, and the magnitude lives in
 * {@code com.slabbed.util.ManualDyEnvelope}. A client cannot express a multi-step or zero-step
 * request at all, because such a packet fails to decode.
 */
public record ManualDyAdjustPayload(long pos, byte direction, int stateId) {

    public static final Identifier CHANNEL = new Identifier("slabbed", "manual_dy_adjust");

    public ManualDyAdjustPayload {
        if (direction != 1 && direction != -1) {
            throw new IllegalArgumentException("manual dy direction must be +1 or -1");
        }
    }

    public void write(PacketByteBuf buffer) {
        buffer.writeLong(pos);
        buffer.writeByte(direction);
        buffer.writeVarInt(stateId);
    }

    public static ManualDyAdjustPayload read(PacketByteBuf buffer) {
        return new ManualDyAdjustPayload(buffer.readLong(), buffer.readByte(), buffer.readVarInt());
    }
}
