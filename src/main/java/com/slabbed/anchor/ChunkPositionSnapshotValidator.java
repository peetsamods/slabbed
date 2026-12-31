package com.slabbed.anchor;

import it.unimi.dsi.fastutil.longs.LongCollection;
import java.util.function.LongConsumer;
import net.minecraft.core.BlockPos;

/** Contextual validation for a position set owned by one synchronized chunk. */
public final class ChunkPositionSnapshotValidator {
    private ChunkPositionSnapshotValidator() {
    }

    public static boolean isValid(
            int ownerChunkX,
            int ownerChunkZ,
            int bottomY,
            int height,
            LongCollection positions) {
        return visitOwnedWorldPositions(
                ownerChunkX, ownerChunkZ, bottomY, height, positions, null);
    }

    /**
     * Visits only positions owned by the expected chunk and world while reporting whether the
     * complete snapshot is valid. This lets a caller safely invalidate the in-bounds portion of a
     * rejected prior snapshot without ever forwarding attacker-selected out-of-bounds positions.
     */
    public static boolean visitOwnedWorldPositions(
            int ownerChunkX,
            int ownerChunkZ,
            int bottomY,
            int height,
            LongCollection positions,
            LongConsumer consumer) {
        if (positions == null || positions.isEmpty()) {
            return true;
        }
        if (height <= 0 || positions.size() > ChunkPositionSetPacketCodec.MAX_DECODED_POSITIONS) {
            return false;
        }

        boolean valid = positions.size() <= 16L * 16L * height;
        long topYExclusive = (long) bottomY + height;
        for (long packed : positions) {
            int x = BlockPos.getX(packed);
            int y = BlockPos.getY(packed);
            int z = BlockPos.getZ(packed);
            boolean owned = (x >> 4) == ownerChunkX
                    && (z >> 4) == ownerChunkZ
                    && y >= bottomY
                    && y < topYExclusive;
            if (!owned) {
                valid = false;
            } else if (consumer != null) {
                consumer.accept(packed);
            }
        }
        return valid;
    }
}
