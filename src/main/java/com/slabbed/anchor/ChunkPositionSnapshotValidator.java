package com.slabbed.anchor;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongCollection;
import net.minecraft.core.BlockPos;

/** Wire expansion and ownership checks shared by synchronized chunk attachments. */
public final class ChunkPositionSnapshotValidator {
    static final int MAX_SECTION_GROUPS = 4_096;
    static final int MAX_DECODED_POSITIONS = 16 * 16 * 512;
    private static final int MIN_SECTION_BYTES = 3 + Long.BYTES;
    private static final long MIN_BLOCK_XZ = -(1L << 25);
    private static final long MAX_BLOCK_XZ = (1L << 25) - 1L;
    private static final long MIN_BLOCK_Y = -(1L << 11);
    private static final long MAX_BLOCK_Y = (1L << 11) - 1L;

    private ChunkPositionSnapshotValidator() {
    }

    static void requireSectionCount(int count, int readableBytes) {
        if (count < 0 || count > MAX_SECTION_GROUPS || count > readableBytes / MIN_SECTION_BYTES) {
            throw new IllegalArgumentException("Invalid synchronized chunk section count");
        }
    }

    static void requirePositionCount(int count) {
        if (count < 0 || count > MAX_DECODED_POSITIONS) {
            throw new IllegalArgumentException("Synchronized chunk snapshot exceeds the position limit");
        }
    }

    static void requireRepresentableSection(int chunkX, int sectionY, int chunkZ) {
        if (!sectionFitsAxis(chunkX, MIN_BLOCK_XZ, MAX_BLOCK_XZ)
                || !sectionFitsAxis(sectionY, MIN_BLOCK_Y, MAX_BLOCK_Y)
                || !sectionFitsAxis(chunkZ, MIN_BLOCK_XZ, MAX_BLOCK_XZ)) {
            throw new IllegalArgumentException("Synchronized chunk section is outside the packed position range");
        }
    }

    private static boolean sectionFitsAxis(int section, long min, long max) {
        long origin = (long) section * 16L;
        return origin >= min && origin + 15L <= max;
    }

    public static boolean ownsPositions(int chunkX, int chunkZ, int minY, int height, LongCollection positions) {
        if (positions == null || positions.isEmpty()) {
            return true;
        }
        if (height <= 0 || positions.size() > Math.min(MAX_DECODED_POSITIONS, 16L * 16L * height)) {
            return false;
        }
        long top = (long) minY + height;
        for (long packed : positions) {
            int y = BlockPos.getY(packed);
            if ((BlockPos.getX(packed) >> 4) != chunkX || (BlockPos.getZ(packed) >> 4) != chunkZ
                    || y < minY || y >= top) {
                return false;
            }
        }
        return true;
    }

    public static boolean ownsPlacementDy(int chunkX, int chunkZ, int minY, int height,
                                          Long2DoubleOpenHashMap snapshot) {
        if (snapshot == null || snapshot.isEmpty()) {
            return true;
        }
        if (!ownsPositions(chunkX, chunkZ, minY, height, snapshot.keySet())) {
            return false;
        }
        for (double dy : snapshot.values()) {
            if (!Double.isFinite(dy)) {
                return false;
            }
        }
        return true;
    }
}
