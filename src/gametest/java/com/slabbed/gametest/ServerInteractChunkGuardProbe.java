package com.slabbed.gametest;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;

/** Test-only trap for packet-selected reads; never loads an absent chunk. */
public final class ServerInteractChunkGuardProbe {
    private static ServerLevel world;
    private static BlockPos target;
    private static Thread owner;
    public static int reads;
    public static boolean rejectReads;

    private ServerInteractChunkGuardProbe() { }

    public static void begin(ServerLevel watchedWorld, BlockPos watchedTarget, boolean reject) {
        world = watchedWorld;
        target = watchedTarget.immutable();
        owner = Thread.currentThread();
        reads = 0;
        rejectReads = reject;
    }

    public static boolean covers(Object queriedWorld, BlockPos pos) {
        return world == queriedWorld && Thread.currentThread() == owner && pos.equals(target);
    }

    public static void end() {
        world = null;
        target = null;
        owner = null;
        rejectReads = false;
    }

    public static final class ReadAttempt extends RuntimeException {
        public ReadAttempt() { super("packet-selected world read before admission"); }
    }
}
