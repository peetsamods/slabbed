package com.slabbed.client;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import com.slabbed.Slabbed;
import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.mixin.client.ClientLevelLevelExtractorAccessor;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Coalesces renderer refreshes after synchronized chunk attachments change. */
public final class SlabAnchorClientSync {

    private static final ThreadLocal<Integer> JOURNAL_AUTHORITATIVE_APPLY_DEPTH =
            ThreadLocal.withInitial(() -> 0);
    private static boolean c3RerenderProbeEnabled;
    private static final Map<Long, Integer> C3_RERENDERS_FOR_TESTS = new HashMap<>();
    private static final BoundedDirtySectionQueue DIRTY_SECTIONS = new BoundedDirtySectionQueue();
    private static ClientLevel dirtyLevel;


    private SlabAnchorClientSync() {
    }

    public static void init() {
        // Bridge: chunk render paths receive ChunkRendererRegion (not a World) and cannot
        // access chunk attachments.  Register a client-world fallback so anchor queries
        // from the model render path resolve correctly after a supporting BS is broken.
        SlabAnchorAttachment.clientAnchorLookup = pos -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.level == null) {
                return false;
            }
            LevelChunk chunk = mc.level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) {
                return false;
            }
            LongOpenHashSet set = com.slabbed.loader.Attachments.get(chunk, SlabAnchorAttachment.ANCHOR_TYPE);
            return set != null && set.contains(pos.asLong());
        };
        SlabAnchorAttachment.clientLoweredSlabCarrierLookup = pos -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.level == null) {
                return false;
            }
            LevelChunk chunk = mc.level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) {
                return false;
            }
            LongOpenHashSet set = com.slabbed.loader.Attachments.get(chunk, SlabAnchorAttachment.LOWERED_SLAB_CARRIER_TYPE);
            return set != null && set.contains(pos.asLong());
        };
        SlabAnchorAttachment.clientCompoundFullBlockAnchorLookup = pos -> {
            LongOpenHashSet set = clientAttachmentSet(pos, SlabAnchorAttachment.COMPOUND_FULL_BLOCK_ANCHOR_TYPE);
            return set != null && set.contains(pos.asLong());
        };
        SlabAnchorAttachment.clientCompoundVisibleSideLowerSlabLookup = pos -> {
            LongOpenHashSet set = clientAttachmentSet(pos, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_LOWER_SLAB_TYPE);
            return set != null && set.contains(pos.asLong());
        };
        SlabAnchorAttachment.clientCompoundVisibleSideUpperSlabLookup = pos -> {
            LongOpenHashSet set = clientAttachmentSet(pos, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_UPPER_SLAB_TYPE);
            return set != null && set.contains(pos.asLong());
        };
        SlabAnchorAttachment.clientCompoundVisibleSideDoubleSlabLookup = pos -> {
            LongOpenHashSet set = clientAttachmentSet(pos, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_DOUBLE_SLAB_TYPE);
            return set != null && set.contains(pos.asLong());
        };
        SlabAnchorAttachment.clientCompoundVisibleOwnerTopSlabLookup = pos -> {
            LongOpenHashSet set = clientAttachmentSet(pos, SlabAnchorAttachment.COMPOUND_VISIBLE_OWNER_TOP_SLAB_TYPE);
            return set != null && set.contains(pos.asLong());
        };
        // Freeze-on-place FLAT marker: same client-world fallback so the model render path sees the
        // frozen-flat state and keeps the piece at dy=0 (no autonomous lowering after reload).
        SlabAnchorAttachment.clientFrozenFlatLookup = pos -> {
            LongOpenHashSet set = clientAttachmentSet(pos, SlabAnchorAttachment.FROZEN_FLAT_TYPE);
            return set != null && set.contains(pos.asLong());
        };
        SlabAnchorAttachment.clientBackingPlacementDyLookup = PlacementDyPredictionJournal::backingFact;
        SlabAnchorAttachment.clientEffectivePlacementDyLookup = PlacementDyPredictionJournal::effectiveFact;

        installSyncObserver();
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (event.getLevel() instanceof ClientLevel && event.getChunk() instanceof LevelChunk chunk) {
                onChunkLoad(chunk);
            }
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload event) -> {
            if (event.getLevel() instanceof ClientLevel level && event.getChunk() instanceof LevelChunk chunk) {
                removeDirtyChunk(level, chunk);
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clearDirtySections());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> drainDirtySections());

    }

    private static void onChunkLoad(LevelChunk chunk) {
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.ANCHOR_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.FROZEN_FLAT_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.LOWERED_SLAB_CARRIER_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.COMPOUND_FULL_BLOCK_ANCHOR_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_LOWER_SLAB_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_UPPER_SLAB_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_DOUBLE_SLAB_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_OWNER_TOP_SLAB_TYPE);
        scheduleRerendersForDyDiff(chunk, null,
                com.slabbed.loader.Attachments.get(chunk, SlabAnchorAttachment.PLACEMENT_DY_TYPE));
    }

    private static LongOpenHashSet clientAttachmentSet(
            BlockPos pos,
            AttachmentType<LongOpenHashSet> attachmentType
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || pos == null) {
            return null;
        }
        LevelChunk chunk = mc.level.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : com.slabbed.loader.Attachments.get(chunk, attachmentType);
    }

    private static boolean observerInstalled;

    /**
     * One global observer of synced attachment values (installed once; NeoForge notifies per decode
     * through the attachment's sync handler). Replaces the Fabric lines' per-chunk listeners.
     */
    private static synchronized void installSyncObserver() {
        if (observerInstalled) {
            return;
        }
        observerInstalled = true;
        SlabAnchorAttachment.setClientSyncObserver(new SlabAnchorAttachment.ClientSyncObserver() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> void onSynced(net.neoforged.neoforge.attachment.IAttachmentHolder holder,
                                     AttachmentType<T> type, T previous, T synced) {
                if (!(holder instanceof LevelChunk chunk)) {
                    return;
                }
                if (type == SlabAnchorAttachment.PLACEMENT_DY_TYPE) {
                    if (JOURNAL_AUTHORITATIVE_APPLY_DEPTH.get() > 0) {
                        return;
                    }
                    scheduleRerendersForDyDiff(chunk,
                            (Long2DoubleOpenHashMap) previous, (Long2DoubleOpenHashMap) synced);
                    return;
                }
                AttachmentType<LongOpenHashSet> setType = (AttachmentType<LongOpenHashSet>) type;
                LongOpenHashSet oldSet = (LongOpenHashSet) previous;
                LongOpenHashSet newSet = (LongOpenHashSet) synced;
                logReloadJumpSync("attachedSet", chunk, setType, oldSet, newSet);
                scheduleRerendersForSets(chunk, oldSet, newSet);
            }
        });
    }

    static void beginJournalAuthoritativeApply() {
        JOURNAL_AUTHORITATIVE_APPLY_DEPTH.set(JOURNAL_AUTHORITATIVE_APPLY_DEPTH.get() + 1);
    }

    static void endJournalAuthoritativeApply() {
        int remaining = JOURNAL_AUTHORITATIVE_APPLY_DEPTH.get() - 1;
        if (remaining <= 0) {
            JOURNAL_AUTHORITATIVE_APPLY_DEPTH.remove();
        } else {
            JOURNAL_AUTHORITATIVE_APPLY_DEPTH.set(remaining);
        }
    }

    public static void scheduleExactPlacementDyRerender(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.levelRenderer == null || pos == null
                || !mc.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
            return;
        }
        recordC3RerenderForTests(pos);
        scheduleAnchorAttachmentRenderRefresh(mc, pos);
    }

    public static synchronized void beginC3RerenderProbeForTests() {
        c3RerenderProbeEnabled = true;
        C3_RERENDERS_FOR_TESTS.clear();
    }

    public static synchronized void resetC3RerenderProbeCountsForTests() {
        C3_RERENDERS_FOR_TESTS.clear();
    }

    public static synchronized int c3RerenderCountForTests(BlockPos pos) {
        return pos == null ? 0 : C3_RERENDERS_FOR_TESTS.getOrDefault(pos.asLong(), 0);
    }

    public static synchronized int c3RerenderCountForTests() {
        return C3_RERENDERS_FOR_TESTS.values().stream().mapToInt(Integer::intValue).sum();
    }

    public static synchronized void stopC3RerenderProbeForTests() {
        c3RerenderProbeEnabled = false;
        C3_RERENDERS_FOR_TESTS.clear();
    }

    private static synchronized void recordC3RerenderForTests(BlockPos pos) {
        if (c3RerenderProbeEnabled && pos != null) {
            C3_RERENDERS_FOR_TESTS.merge(pos.asLong(), 1, Integer::sum);
        }
    }

    private static synchronized void scheduleRerendersForDyDiff(
            LevelChunk chunk, Long2DoubleOpenHashMap previous, Long2DoubleOpenHashMap next) {
        if (!canQueueSnapshot(chunk)) {
            return;
        }
        var sections = new LinkedHashMap<Integer, BoundedDirtySectionQueue.DirtyBounds>();
        if (previous != null) {
            for (var entry : previous.long2DoubleEntrySet()) {
                long key = entry.getLongKey();
                if (next == null || !next.containsKey(key)
                        || Double.doubleToRawLongBits(entry.getDoubleValue())
                        != Double.doubleToRawLongBits(next.get(key))) {
                    collectOwnedSection(chunk, key, sections);
                }
            }
        }
        if (next != null) {
            for (long key : next.keySet()) {
                if (previous == null || !previous.containsKey(key)) {
                    collectOwnedSection(chunk, key, sections);
                }
            }
        }
        enqueueSections(chunk, sections);
    }

    private static void scheduleInitialRerenders(LevelChunk chunk, AttachmentType<LongOpenHashSet> attachmentType) {
        LongOpenHashSet initial = com.slabbed.loader.Attachments.get(chunk, attachmentType);
        logReloadJumpSync("initialRerenderCheck", chunk, attachmentType, null, initial);
        scheduleRerendersForSets(chunk, null, initial);
    }

    private static synchronized void scheduleRerendersForSets(
            LevelChunk chunk, LongOpenHashSet previous, LongOpenHashSet next) {
        if (!canQueueSnapshot(chunk)) {
            return;
        }
        var sections = new LinkedHashMap<Integer, BoundedDirtySectionQueue.DirtyBounds>();
        if (previous != null) {
            for (long key : previous) {
                if (next == null || !next.contains(key)) {
                    collectOwnedSection(chunk, key, sections);
                }
            }
        }
        if (next != null) {
            for (long key : next) {
                if (previous == null || !previous.contains(key)) {
                    collectOwnedSection(chunk, key, sections);
                }
            }
        }
        enqueueSections(chunk, sections);
    }

    private static boolean canQueueSnapshot(LevelChunk chunk) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || chunk.getLevel() != level) {
            return false;
        }
        if (dirtyLevel != level) {
            DIRTY_SECTIONS.clear();
            dirtyLevel = level;
        }
        // The loader has already validated the value. A pending renderer reload covers it.
        return !DIRTY_SECTIONS.isCoalescingForRendererReload();
    }

    private static void collectOwnedSection(LevelChunk chunk, long packed,
                                            Map<Integer, BoundedDirtySectionQueue.DirtyBounds> sections) {
        int x = BlockPos.getX(packed);
        int y = BlockPos.getY(packed);
        int z = BlockPos.getZ(packed);
        int chunkX = chunk.getPos().x();
        int chunkZ = chunk.getPos().z();
        if ((x >> 4) != chunkX || (z >> 4) != chunkZ || y < chunk.getMinY() || y > chunk.getMaxY()) {
            return;
        }

        // Every changed block in a section uses the same renderer dirty box. A full-section
        // entry coalesces both attachment types and charges that section once against the budget.
        int sectionY = y >> 4;
        if (!sections.containsKey(sectionY)) {
            int x0 = chunkX << 4;
            int y0 = sectionY << 4;
            int z0 = chunkZ << 4;
            sections.put(sectionY, new BoundedDirtySectionQueue.DirtyBounds(
                    x0, y0, z0, x0 + 15, y0 + 15, z0 + 15));
        }
    }

    private static void enqueueSections(LevelChunk chunk, Map<Integer, BoundedDirtySectionQueue.DirtyBounds> sections) {
        if (!DIRTY_SECTIONS.enqueueAll(chunk.getPos().x(), chunk.getPos().z(), sections)) {
            DIRTY_SECTIONS.beginRendererRecovery();
        }
    }

    private static synchronized void drainDirtySections() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || dirtyLevel != level) {
            clearDirtySections();
            return;
        }
        var extractor = ((ClientLevelLevelExtractorAccessor) level).slabbed$levelExtractor();
        if (extractor == null || mc.levelRenderer == null) {
            return;
        }
        DIRTY_SECTIONS.tickRendererRecovery();
        if (DIRTY_SECTIONS.consumeRendererReloadRequired()) {
            extractor.allChanged();
            return;
        }
        DIRTY_SECTIONS.drain(BoundedDirtySectionQueue.MAX_SECTIONS_PER_DRAIN,
                BoundedDirtySectionQueue.MAX_CELLS_PER_DRAIN, 0, 0, 0, region -> {
                    int x = region.minX();
                    int y = region.minY();
                    int z = region.minZ();
                    if (level.getChunkSource().hasChunk(x >> 4, z >> 4)) {
                        SlabImportantRemesh.dirtyImportant(level,
                                SlabGeometricRemeshScheduler.anchorAttachmentDirtySectionBox(x, y, z));
                    }
                });
    }

    private static synchronized void removeDirtyChunk(ClientLevel level, LevelChunk chunk) {
        if (dirtyLevel == level) {
            DIRTY_SECTIONS.removeChunk(chunk.getPos().x(), chunk.getPos().z());
        }
    }

    private static synchronized void clearDirtySections() {
        DIRTY_SECTIONS.clear();
        dirtyLevel = null;
    }

    /** Local prediction redraws immediately. Bulk synchronized attachments use the tick queue. */
    private static void scheduleAnchorAttachmentRenderRefresh(Minecraft mc, BlockPos pos) {
        SlabGeometricRemeshScheduler.SectionBox box =
                SlabGeometricRemeshScheduler.anchorAttachmentDirtySectionBox(pos.getX(), pos.getY(), pos.getZ());
        SlabImportantRemesh.dirtyImportant(mc.level, box);
    }

    private static boolean reloadJumpRecorderEnabled() {
        return Boolean.getBoolean("slabbed.beta4ReloadJumpRecorder");
    }

    private static String labelForAttachment(AttachmentType<LongOpenHashSet> attachmentType) {
        if (attachmentType == SlabAnchorAttachment.ANCHOR_TYPE) {
            return "persistentFullBlockAnchor";
        }
        if (attachmentType == SlabAnchorAttachment.LOWERED_SLAB_CARRIER_TYPE) {
            return "persistentLoweredSlabCarrier";
        }
        if (attachmentType == SlabAnchorAttachment.COMPOUND_FULL_BLOCK_ANCHOR_TYPE) {
            return "compoundFullBlockAnchor";
        }
        if (attachmentType == SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_LOWER_SLAB_TYPE) {
            return "compoundVisibleSideLowerSlab";
        }
        if (attachmentType == SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_UPPER_SLAB_TYPE) {
            return "compoundVisibleSideUpperSlab";
        }
        if (attachmentType == SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_DOUBLE_SLAB_TYPE) {
            return "compoundVisibleSideDoubleSlab";
        }
        if (attachmentType == SlabAnchorAttachment.COMPOUND_VISIBLE_OWNER_TOP_SLAB_TYPE) {
            return "compoundVisibleOwnerTopSlab";
        }
        return "unknownAttachment";
    }

    private static boolean modelDyRecorderEnabled() {
        return Boolean.getBoolean("slabbed.beta4ModelDyRecorder");
    }

    private static void logReloadJumpSync(
            String event,
            LevelChunk chunk,
            AttachmentType<LongOpenHashSet> attachmentType,
            LongOpenHashSet oldSet,
            LongOpenHashSet newSet
    ) {
        String type = labelForAttachment(attachmentType);
        logCompoundVisibleClientSync(event, type, chunk, attachmentType, oldSet, newSet);
        if (!reloadJumpRecorderEnabled()) {
            logModelDyRerenderEvent(event, type, chunk, oldSet, newSet);
            return;
        }

        Slabbed.LOGGER.info(
                "[BETA4_RELOAD_JUMP_SYNC] event={} type={} chunk={} oldCount={} newCount={} rerenderTriggered={}",
                event,
                type,
                chunk.getPos(),
                oldSet == null ? 0 : oldSet.size(),
                newSet == null ? 0 : newSet.size(),
                newSet != null && !newSet.isEmpty());
        logModelDyRerenderEvent(event, type, chunk, oldSet, newSet);
    }

    private static void logModelDyRerenderEvent(
            String event,
            String type,
            LevelChunk chunk,
            LongOpenHashSet oldSet,
            LongOpenHashSet newSet
    ) {
        if (!modelDyRecorderEnabled()) {
            return;
        }
        Slabbed.LOGGER.info(
                "[BETA4_MODEL_DY_RERENDER] event={} type={} chunk={} oldCount={} newCount={} rerenderTriggered={} watchedInsideChunk={}",
                event,
                type,
                chunk.getPos(),
                oldSet == null ? 0 : oldSet.size(),
                newSet == null ? 0 : newSet.size(),
                newSet != null && !newSet.isEmpty(),
                watchedPositionsInsideChunk(chunk));
    }

    private static void logCompoundVisibleClientSync(
            String event,
            String type,
            LevelChunk chunk,
            AttachmentType<LongOpenHashSet> attachmentType,
            LongOpenHashSet oldSet,
            LongOpenHashSet newSet
    ) {
        if (!SlabAnchorAttachment.beta4CompoundVisibleRenderTraceEnabled()
                || !SlabAnchorAttachment.isCompoundVisibleAttachmentType(attachmentType)) {
            return;
        }
        boolean oldPresent = oldSet != null && !oldSet.isEmpty();
        boolean newPresent = newSet != null && !newSet.isEmpty();
        if (!oldPresent && !newPresent) {
            return;
        }
        Slabbed.LOGGER.info(
                "[BETA4_COMPOUND_VISIBLE_RENDER_TRACE_CLIENT_SYNC] event={} pos=chunk marker={} serverMarker=n/a clientMarker={} modelViewType=World slabSupportDy=n/a clientDy=n/a candidateRerenderScheduled={} neighborRerenderScheduled={}",
                event,
                type,
                newPresent,
                newPresent,
                newPresent);
    }

    private static String watchedPositionsInsideChunk(LevelChunk chunk) {
        String raw = System.getProperty("slabbed.beta4ModelDyRecorderWatch", "");
        if (raw.isBlank()) {
            return "none";
        }
        StringBuilder builder = new StringBuilder();
        for (String entry : raw.split(";")) {
            BlockPos pos = parseWatchedPos(entry);
            if (pos != null
                    && (pos.getX() >> 4) == chunk.getPos().x()
                    && (pos.getZ() >> 4) == chunk.getPos().z()) {
                if (!builder.isEmpty()) {
                    builder.append('|');
                }
                builder.append(pos.toShortString());
            }
        }
        return builder.isEmpty() ? "none" : builder.toString();
    }

    private static BlockPos parseWatchedPos(String raw) {
        String[] parts = raw.trim().split(",");
        if (parts.length != 3) {
            return null;
        }
        try {
            return new BlockPos(
                    Integer.parseInt(parts[0].trim()),
                    Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim()));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
