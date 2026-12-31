package com.slabbed.anchor;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Main-thread queue for attachment-driven cache refresh and render invalidation.
 *
 * <p>Entries coalesce by chunk section. Chunks rotate after each poll so a dense chunk cannot
 * starve sparse updates in another chunk. Capacity checks are atomic: an update is either merged
 * completely or rejected without displacing older accepted work.
 */
public final class BoundedDirtySectionQueue {
    static final int MAX_PENDING_SECTIONS = 4_096;
    static final int MAX_PENDING_CHUNKS = MAX_PENDING_SECTIONS;
    static final int MAX_SECTIONS_PER_CHUNK = MAX_PENDING_SECTIONS;
    public static final int MAX_SECTIONS_PER_DRAIN = 32;
    public static final long MAX_CELLS_PER_DRAIN = 65_536L;
    static final int RENDERER_RECOVERY_COOLDOWN_TICKS =
            MAX_PENDING_SECTIONS / MAX_SECTIONS_PER_DRAIN;

    private final LinkedHashMap<ChunkKey, LinkedHashMap<Integer, DirtyBounds>> chunks =
            new LinkedHashMap<>();
    private int sectionCount;
    private boolean rendererReloadRequired;
    private boolean coalescingForRendererReload;
    private int rendererReloadCooldownTicks;

    public boolean enqueueAll(int chunkX, int chunkZ, Map<Integer, DirtyBounds> dirtySections) {
        if (dirtySections.isEmpty()) {
            return true;
        }
        if (dirtySections.size() > MAX_SECTIONS_PER_CHUNK) {
            return false;
        }

        ChunkKey chunkKey = new ChunkKey(chunkX, chunkZ);
        LinkedHashMap<Integer, DirtyBounds> existing = chunks.get(chunkKey);
        int newSections = 0;
        for (Map.Entry<Integer, DirtyBounds> entry : dirtySections.entrySet()) {
            DirtyBounds bounds = entry.getValue();
            if (bounds == null || !bounds.isOwnedBy(chunkX, entry.getKey(), chunkZ)) {
                return false;
            }
            if (existing == null || !existing.containsKey(entry.getKey())) {
                newSections++;
            }
        }

        // A pending full renderer rebuild already covers the latest attachment state. Continue
        // validating every update, but do not retain duplicate section work while it is coalesced.
        if (coalescingForRendererReload) {
            return true;
        }

        int existingChunkSections = existing == null ? 0 : existing.size();
        if (existingChunkSections + newSections > MAX_SECTIONS_PER_CHUNK
                || sectionCount + newSections > MAX_PENDING_SECTIONS
                || (existing == null && chunks.size() >= MAX_PENDING_CHUNKS)) {
            return false;
        }

        if (existing == null) {
            existing = new LinkedHashMap<>();
            chunks.put(chunkKey, existing);
        }
        for (Map.Entry<Integer, DirtyBounds> entry : dirtySections.entrySet()) {
            existing.merge(entry.getKey(), entry.getValue(), DirtyBounds::include);
        }
        sectionCount += newSections;
        return true;
    }

    public DrainResult drain(
            int maxSections,
            long maxCells,
            int horizontalMargin,
            int belowMargin,
            int aboveMargin,
            Consumer<RenderRegion> consumer) {
        if (maxSections <= 0 || maxCells <= 0L) {
            throw new IllegalArgumentException("Drain budgets must be positive");
        }

        int processedSections = 0;
        long processedCells = 0L;
        while (processedSections < maxSections && sectionCount > 0) {
            DirtyRegion dirty = firstRegion();
            RenderRegion expanded = dirty.bounds().expand(
                    horizontalMargin, belowMargin, aboveMargin);
            long expandedCells = expanded.cellCount();
            if (expandedCells > maxCells - processedCells) {
                break;
            }

            removeFirstRegion();
            consumer.accept(expanded);
            processedSections++;
            processedCells += expandedCells;
        }
        return new DrainResult(processedSections, processedCells);
    }

    public void removeChunk(int chunkX, int chunkZ) {
        LinkedHashMap<Integer, DirtyBounds> removed = chunks.remove(new ChunkKey(chunkX, chunkZ));
        if (removed != null) {
            sectionCount -= removed.size();
        }
    }

    public void clear() {
        chunks.clear();
        sectionCount = 0;
        rendererReloadRequired = false;
        coalescingForRendererReload = false;
        rendererReloadCooldownTicks = 0;
    }

    /**
     * Coalesces an over-capacity backlog into one full renderer rebuild without changing
     * attachment trust. Subsequent updates are still structurally checked by {@link #enqueueAll}
     * and are represented by the pending rebuild instead of growing another queue.
     */
    public boolean beginRendererRecovery() {
        if (coalescingForRendererReload) {
            return false;
        }
        chunks.clear();
        sectionCount = 0;
        coalescingForRendererReload = true;
        if (rendererReloadCooldownTicks == 0) {
            rendererReloadRequired = true;
        }
        return true;
    }

    /** Advances the bounded cooldown that prevents a sustained update burst from reloading each tick. */
    public void tickRendererRecovery() {
        if (rendererReloadCooldownTicks > 0) {
            rendererReloadCooldownTicks--;
        }
        if (coalescingForRendererReload
                && rendererReloadCooldownTicks == 0
                && !rendererReloadRequired) {
            rendererReloadRequired = true;
        }
    }

    boolean isCoalescingForRendererReload() {
        return coalescingForRendererReload;
    }

    public boolean consumeRendererReloadRequired() {
        if (!rendererReloadRequired) {
            return false;
        }
        rendererReloadRequired = false;
        coalescingForRendererReload = false;
        rendererReloadCooldownTicks = RENDERER_RECOVERY_COOLDOWN_TICKS;
        return true;
    }

    int size() {
        return sectionCount;
    }

    private DirtyRegion firstRegion() {
        Map.Entry<ChunkKey, LinkedHashMap<Integer, DirtyBounds>> chunk =
                chunks.entrySet().iterator().next();
        Map.Entry<Integer, DirtyBounds> section = chunk.getValue().entrySet().iterator().next();
        return new DirtyRegion(chunk.getKey(), section.getKey(), section.getValue());
    }

    private void removeFirstRegion() {
        Iterator<Map.Entry<ChunkKey, LinkedHashMap<Integer, DirtyBounds>>> chunkIterator =
                chunks.entrySet().iterator();
        Map.Entry<ChunkKey, LinkedHashMap<Integer, DirtyBounds>> chunk = chunkIterator.next();
        chunkIterator.remove();

        Iterator<Map.Entry<Integer, DirtyBounds>> sectionIterator =
                chunk.getValue().entrySet().iterator();
        sectionIterator.next();
        sectionIterator.remove();
        sectionCount--;

        if (!chunk.getValue().isEmpty()) {
            chunks.put(chunk.getKey(), chunk.getValue());
        }
    }

    public record DirtyBounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public DirtyBounds {
            if (minX > maxX || minY > maxY || minZ > maxZ) {
                throw new IllegalArgumentException("Dirty bounds must not be inverted");
            }
        }

        public static DirtyBounds at(int x, int y, int z) {
            return new DirtyBounds(x, y, z, x, y, z);
        }

        DirtyBounds include(int x, int y, int z) {
            return new DirtyBounds(
                    Math.min(minX, x),
                    Math.min(minY, y),
                    Math.min(minZ, z),
                    Math.max(maxX, x),
                    Math.max(maxY, y),
                    Math.max(maxZ, z));
        }

        DirtyBounds include(DirtyBounds other) {
            return new DirtyBounds(
                    Math.min(minX, other.minX),
                    Math.min(minY, other.minY),
                    Math.min(minZ, other.minZ),
                    Math.max(maxX, other.maxX),
                    Math.max(maxY, other.maxY),
                    Math.max(maxZ, other.maxZ));
        }

        boolean isOwnedBy(int chunkX, int sectionY, int chunkZ) {
            return (minX >> 4) == chunkX
                    && (maxX >> 4) == chunkX
                    && (minY >> 4) == sectionY
                    && (maxY >> 4) == sectionY
                    && (minZ >> 4) == chunkZ
                    && (maxZ >> 4) == chunkZ;
        }

        RenderRegion expand(int horizontalMargin, int belowMargin, int aboveMargin) {
            if (horizontalMargin < 0 || belowMargin < 0 || aboveMargin < 0) {
                throw new IllegalArgumentException("Render margins must not be negative");
            }
            return new RenderRegion(
                    minX - horizontalMargin,
                    minY - belowMargin,
                    minZ - horizontalMargin,
                    maxX + horizontalMargin,
                    maxY + aboveMargin,
                    maxZ + horizontalMargin);
        }
    }

    public record RenderRegion(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        long cellCount() {
            long xSize = (long) maxX - minX + 1L;
            long ySize = (long) maxY - minY + 1L;
            long zSize = (long) maxZ - minZ + 1L;
            return xSize * ySize * zSize;
        }
    }

    public record DrainResult(int sections, long cells) {
    }

    private record ChunkKey(int chunkX, int chunkZ) {
    }

    private record DirtyRegion(ChunkKey chunk, int sectionY, DirtyBounds bounds) {
    }
}
