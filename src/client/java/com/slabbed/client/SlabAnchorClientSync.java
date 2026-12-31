package com.slabbed.client;

import com.slabbed.Slabbed;
import com.slabbed.anchor.BoundedDirtySectionQueue;
import com.slabbed.anchor.BoundedDirtySectionQueue.DirtyBounds;
import com.slabbed.anchor.ChunkPositionSnapshotValidator;
import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.anchor.PublishedRenderAttachments;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.HashMap;
import java.util.Map;
import java.util.List;

/**
 * Schedules a client-side block rerender for every anchored/lowered-carrier
 * section affected by a synced chunk attachment change.
 *
 * <p>Without this, the first chunk render may run before the attachment sync
 * packet arrives, causing {@code SlabSupport.getYOffset} to return 0.0 (no
 * anchor yet) and leaving the block visually un-lowered.  When the attachment
 * packet arrives moments later no rerender is otherwise triggered, so the
 * visual stays stale until something else forces a section rebuild.
 *
 * <p>Fix: hook {@code AttachmentTarget.onAttachedSet} on every newly-loaded
 * client chunk and coalesce the affected sections before refreshing the renderer.
 */
@Environment(EnvType.CLIENT)
public final class SlabAnchorClientSync {

    private static final PublishedRenderAttachments RENDER_ATTACHMENTS = new PublishedRenderAttachments();
    private static final BoundedDirtySectionQueue PENDING_RERENDERS = new BoundedDirtySectionQueue();
    private static final List<AttachmentType<LongOpenHashSet>> RENDER_MARKERS = List.of(
            SlabAnchorAttachment.ANCHOR_TYPE,
            SlabAnchorAttachment.FROZEN_FLAT_TYPE,
            SlabAnchorAttachment.LOWERED_SLAB_CARRIER_TYPE,
            SlabAnchorAttachment.COMPOUND_FULL_BLOCK_ANCHOR_TYPE,
            SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_LOWER_SLAB_TYPE,
            SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_UPPER_SLAB_TYPE,
            SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_DOUBLE_SLAB_TYPE,
            SlabAnchorAttachment.COMPOUND_VISIBLE_OWNER_TOP_SLAB_TYPE);

    private static final ThreadLocal<Integer> JOURNAL_AUTHORITATIVE_APPLY_DEPTH =
            ThreadLocal.withInitial(() -> 0);
    private static boolean c3RerenderProbeEnabled;
    private static final Map<Long, Integer> C3_RERENDERS_FOR_TESTS = new HashMap<>();

    private SlabAnchorClientSync() {
    }

    public static void init() {
        // Render readers see only published copies, including legacy marker bridges.
        SlabAnchorAttachment.clientAnchorLookup = pos -> renderMarker(0, pos);
        SlabAnchorAttachment.clientFrozenFlatLookup = pos -> renderMarker(1, pos);
        SlabAnchorAttachment.clientLoweredSlabCarrierLookup = pos -> renderMarker(2, pos);
        SlabAnchorAttachment.clientCompoundFullBlockAnchorLookup = pos -> renderMarker(3, pos);
        SlabAnchorAttachment.clientCompoundVisibleSideLowerSlabLookup = pos -> renderMarker(4, pos);
        SlabAnchorAttachment.clientCompoundVisibleSideUpperSlabLookup = pos -> renderMarker(5, pos);
        SlabAnchorAttachment.clientCompoundVisibleSideDoubleSlabLookup = pos -> renderMarker(6, pos);
        SlabAnchorAttachment.clientCompoundVisibleOwnerTopSlabLookup = pos -> renderMarker(7, pos);
        SlabAnchorAttachment.clientRenderMarkerLookup = SlabAnchorClientSync::renderMarker;
        SlabAnchorAttachment.clientBackingPlacementDyLookup = PlacementDyPredictionJournal::backingFact;
        SlabAnchorAttachment.clientEffectivePlacementDyLookup = PlacementDyPredictionJournal::effectiveFact;

        RENDER_ATTACHMENTS.reset(Minecraft.getInstance().level);
        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> {
            PENDING_RERENDERS.clear();
            RENDER_ATTACHMENTS.activate(level);
        });
        ClientPlayConnectionEvents.INIT.register((handler, client) -> resetRenderState());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> resetRenderState());
        ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
            if (RENDER_ATTACHMENTS.capture().level() == level) {
                PENDING_RERENDERS.removeChunk(chunk.getPos().x(), chunk.getPos().z());
            }
            RENDER_ATTACHMENTS.unload(level, ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z()), chunk);
        });
        ClientTickEvents.END_CLIENT_TICK.register(SlabAnchorClientSync::drainRerenders);
        ClientChunkEvents.CHUNK_LOAD.register(SlabAnchorClientSync::onChunkLoad);
    }

    private static void resetRenderState() {
        PENDING_RERENDERS.clear();
        RENDER_ATTACHMENTS.reset(null);
    }

    public static boolean isSyncedSnapshotValid(LevelChunk chunk, AttachmentType<?> type, Object value) {
        if (value == null) return true;
        int x = chunk.getPos().x();
        int z = chunk.getPos().z();
        int minY = chunk.getLevel().getMinY();
        int height = chunk.getLevel().getHeight();
        if (type == SlabAnchorAttachment.PLACEMENT_DY_TYPE) {
            if (!(value instanceof Long2DoubleOpenHashMap map)
                    || !ChunkPositionSnapshotValidator.isValid(x, z, minY, height, map.keySet())) return false;
            for (double dy : map.values()) {
                if (!Double.isFinite(dy)) return false;
            }
        } else if (RENDER_MARKERS.contains(type)) {
            return value instanceof LongOpenHashSet set
                    && ChunkPositionSnapshotValidator.isValid(x, z, minY, height, set);
        }
        return true;
    }

    private static void drainRerenders(Minecraft mc) {
        if (mc.level == null || mc.levelRenderer == null || RENDER_ATTACHMENTS.capture().level() != mc.level) {
            return;
        }
        PENDING_RERENDERS.tickRendererRecovery();
        if (PENDING_RERENDERS.consumeRendererReloadRequired()) {
            mc.levelExtractor.allChanged();
            return;
        }
        // Each region lies within one source section. The canonical conversion marks a fixed
        // neighborhood for both plain anchors and compound markers.
        PENDING_RERENDERS.drain(BoundedDirtySectionQueue.MAX_SECTIONS_PER_DRAIN,
                BoundedDirtySectionQueue.MAX_CELLS_PER_DRAIN, 0, 0, 0, region ->
                        SlabImportantRemesh.dirtyImportant(mc.level,
                                SlabGeometricRemeshScheduler.anchorAttachmentDirtySectionBox(
                                        region.minX(), region.minY(), region.minZ())));
    }

    private static void onChunkLoad(net.minecraft.client.multiplayer.ClientLevel world, LevelChunk chunk) {
        if (RENDER_ATTACHMENTS.capture().level() != world) {
            if (Minecraft.getInstance().level != world) {
                return;
            }
            RENDER_ATTACHMENTS.activate(world);
        }
        logReloadJumpSync("chunkLoad", chunk, SlabAnchorAttachment.ANCHOR_TYPE, null,
                chunk.getAttached(SlabAnchorAttachment.ANCHOR_TYPE));
        logReloadJumpSync("chunkLoad", chunk, SlabAnchorAttachment.LOWERED_SLAB_CARRIER_TYPE, null,
                chunk.getAttached(SlabAnchorAttachment.LOWERED_SLAB_CARRIER_TYPE));
        logReloadJumpSync("chunkLoad", chunk, SlabAnchorAttachment.COMPOUND_FULL_BLOCK_ANCHOR_TYPE, null,
                chunk.getAttached(SlabAnchorAttachment.COMPOUND_FULL_BLOCK_ANCHOR_TYPE));
        logReloadJumpSync("chunkLoad", chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_LOWER_SLAB_TYPE, null,
                chunk.getAttached(SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_LOWER_SLAB_TYPE));
        logReloadJumpSync("chunkLoad", chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_UPPER_SLAB_TYPE, null,
                chunk.getAttached(SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_UPPER_SLAB_TYPE));
        logReloadJumpSync("chunkLoad", chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_DOUBLE_SLAB_TYPE, null,
                chunk.getAttached(SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_DOUBLE_SLAB_TYPE));
        logReloadJumpSync("chunkLoad", chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_OWNER_TOP_SLAB_TYPE, null,
                chunk.getAttached(SlabAnchorAttachment.COMPOUND_VISIBLE_OWNER_TOP_SLAB_TYPE));

        // Register listener for future attachment changes (e.g. live anchor add/remove sync).
        registerRerenderListener(world, chunk, SlabAnchorAttachment.ANCHOR_TYPE);
        registerRerenderListener(world, chunk, SlabAnchorAttachment.FROZEN_FLAT_TYPE);
        registerRerenderListener(world, chunk, SlabAnchorAttachment.LOWERED_SLAB_CARRIER_TYPE);
        registerRerenderListener(world, chunk, SlabAnchorAttachment.COMPOUND_FULL_BLOCK_ANCHOR_TYPE);
        registerRerenderListener(world, chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_LOWER_SLAB_TYPE);
        registerRerenderListener(world, chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_UPPER_SLAB_TYPE);
        registerRerenderListener(world, chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_DOUBLE_SLAB_TYPE);
        registerRerenderListener(world, chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_OWNER_TOP_SLAB_TYPE);
        registerDyRerenderListener(world, chunk);
        Long2DoubleOpenHashMap initialDy = chunk.getAttached(SlabAnchorAttachment.PLACEMENT_DY_TYPE);
        if (!isSyncedSnapshotValid(chunk, SlabAnchorAttachment.PLACEMENT_DY_TYPE, initialDy)) {
            initialDy = null;
        }
        long[] positions = dyPositions(initialDy);
        long[][] markers = new long[RENDER_MARKERS.size()][];
        for (int i = 0; i < markers.length; i++) {
            AttachmentType<LongOpenHashSet> type = RENDER_MARKERS.get(i);
            LongOpenHashSet set = chunk.getAttached(type);
            markers[i] = markerPositions(isSyncedSnapshotValid(chunk, type, set) ? set : null);
        }
        RENDER_ATTACHMENTS.load(world, ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z()), chunk,
                positions, dyBits(initialDy, positions), markers);

        // Also handle any attachment value already present at chunk-load time.
        // This covers the case where the chunk attachment sync packet arrived before
        // CHUNK_LOAD (or together with the initial chunk data), so onAttachedSet never
        // fires but the attachment is already populated.
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.ANCHOR_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.FROZEN_FLAT_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.LOWERED_SLAB_CARRIER_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.COMPOUND_FULL_BLOCK_ANCHOR_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_LOWER_SLAB_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_UPPER_SLAB_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_SIDE_DOUBLE_SLAB_TYPE);
        scheduleInitialRerenders(chunk, SlabAnchorAttachment.COMPOUND_VISIBLE_OWNER_TOP_SLAB_TYPE);
        if (initialDy != null) enqueuePositions(chunk, initialDy.keySet());
    }

    static PublishedRenderAttachments.View captureRenderAttachments() {
        return RENDER_ATTACHMENTS.capture();
    }

    static SlabAnchorAttachment.PlacementDyFact renderBackingFact(
            PublishedRenderAttachments.View snapshot, BlockGetter view, BlockPos pos) {
        Object level = view instanceof Level ? view : snapshot.level();
        return snapshot.fact(level, ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4), pos.asLong());
    }

    private static boolean renderMarker(int marker, BlockPos pos) {
        if (pos == null) {
            return false;
        }
        PublishedRenderAttachments.View snapshot = PlacementDyPredictionJournal.capturedRenderBacking();
        return snapshot.contains(snapshot.level(),
                ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4), marker, pos.asLong());
    }

    private static Boolean renderMarker(BlockGetter view, BlockPos pos,
                                        AttachmentType<LongOpenHashSet> type) {
        if (view instanceof Level && Minecraft.getInstance().isSameThread()
                && !PlacementDyPredictionJournal.isRenderReadActive()) {
            return null;
        }
        PublishedRenderAttachments.View snapshot = PlacementDyPredictionJournal.capturedRenderBacking();
        Object level = view instanceof Level ? view : snapshot.level();
        return snapshot.contains(level, ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4),
                RENDER_MARKERS.indexOf(type), pos.asLong());
    }

    private static long[] markerPositions(LongOpenHashSet set) {
        return set == null ? new long[0] : set.toLongArray();
    }

    private static long[] dyPositions(Long2DoubleOpenHashMap map) {
        return map == null ? new long[0] : map.keySet().toLongArray();
    }

    private static long[] dyBits(Long2DoubleOpenHashMap map, long[] positions) {
        long[] bits = new long[positions.length];
        for (int i = 0; i < positions.length; i++) {
            bits[i] = Double.doubleToRawLongBits(map.get(positions[i]));
        }
        return bits;
    }

    private static void registerRerenderListener(
            ClientLevel world, LevelChunk chunk,
            AttachmentType<LongOpenHashSet> attachmentType
    ) {
        int marker = RENDER_MARKERS.indexOf(attachmentType);
        chunk.<LongOpenHashSet>onAttachedSet(attachmentType).register((oldSet, newSet) -> {
            if (!RENDER_ATTACHMENTS.updateMarker(world, ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z()), chunk,
                    marker, markerPositions(newSet))) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.levelRenderer == null) {
                return;
            }
            logReloadJumpSync("attachedSet", chunk, attachmentType, oldSet, newSet);
            enqueueMarkerChanges(chunk, oldSet, newSet);
        });
    }

    /** FROZEN-DY (Step 0): re-mesh a section when its stored placement heights sync, like the flags. */
    private static void registerDyRerenderListener(ClientLevel world, LevelChunk chunk) {
        chunk.<it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap>onAttachedSet(SlabAnchorAttachment.PLACEMENT_DY_TYPE)
                .register((oldMap, newMap) -> {
                    // Publication also runs during journal apply, before its overlay is retired.
                    long[] positions = dyPositions(newMap);
                    if (!RENDER_ATTACHMENTS.updateDy(world, ChunkPos.pack(chunk.getPos().x(), chunk.getPos().z()), chunk,
                            positions, dyBits(newMap, positions))) {
                        return;
                    }
                    if (JOURNAL_AUTHORITATIVE_APPLY_DEPTH.get() > 0) {
                        return;
                    }
                    Minecraft mc = Minecraft.getInstance();
                    if (mc.levelRenderer == null) {
                        return;
                    }
                    enqueueDyChanges(chunk, oldMap, newMap);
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

    private static void enqueueDyChanges(
            LevelChunk chunk, Long2DoubleOpenHashMap oldMap, Long2DoubleOpenHashMap newMap) {
        Map<Integer, DirtyBounds> sections = new HashMap<>();
        if (oldMap != null) {
            for (long key : oldMap.keySet()) {
                if (newMap == null || !newMap.containsKey(key)) {
                    if (c3RerenderProbeEnabled) recordC3RerenderForTests(BlockPos.of(key));
                    includeSection(sections, key);
                }
            }
        }
        if (newMap != null) {
            for (long key : newMap.keySet()) {
                if (oldMap == null || !oldMap.containsKey(key)
                        || Double.doubleToRawLongBits(oldMap.get(key))
                        != Double.doubleToRawLongBits(newMap.get(key))) {
                    if (c3RerenderProbeEnabled) recordC3RerenderForTests(BlockPos.of(key));
                    includeSection(sections, key);
                }
            }
        }
        enqueueSections(chunk, sections);
    }

    private static void scheduleInitialRerenders(
            LevelChunk chunk, AttachmentType<LongOpenHashSet> attachmentType) {
        LongOpenHashSet initial = chunk.getAttached(attachmentType);
        logReloadJumpSync("initialRerenderCheck", chunk, attachmentType, null, initial);
        if (initial != null && isSyncedSnapshotValid(chunk, attachmentType, initial)) {
            enqueuePositions(chunk, initial);
        }
    }

    private static void enqueueMarkerChanges(LevelChunk chunk, LongOpenHashSet oldSet, LongOpenHashSet newSet) {
        Map<Integer, DirtyBounds> sections = new HashMap<>();
        if (oldSet != null) {
            for (long key : oldSet) {
                if (newSet == null || !newSet.contains(key)) includeSection(sections, key);
            }
        }
        if (newSet != null) {
            for (long key : newSet) {
                if (oldSet == null || !oldSet.contains(key)) includeSection(sections, key);
            }
        }
        enqueueSections(chunk, sections);
    }

    private static void enqueuePositions(LevelChunk chunk, it.unimi.dsi.fastutil.longs.LongIterable positions) {
        Map<Integer, DirtyBounds> sections = new HashMap<>();
        for (long key : positions) includeSection(sections, key);
        enqueueSections(chunk, sections);
    }

    private static void includeSection(Map<Integer, DirtyBounds> sections, long key) {
        int y = BlockPos.getY(key);
        int sectionY = y >> 4;
        if (!sections.containsKey(sectionY)) {
            sections.put(sectionY, DirtyBounds.at(BlockPos.getX(key), y, BlockPos.getZ(key)));
        }
    }

    private static void enqueueSections(LevelChunk chunk, Map<Integer, DirtyBounds> sections) {
        if (!PENDING_RERENDERS.enqueueAll(chunk.getPos().x(), chunk.getPos().z(), sections)) {
            PENDING_RERENDERS.beginRendererRecovery();
        }
    }

    /**
     * Re-mesh for a PLAIN anchor attachment change (the non-{@code COMPOUND_VISIBLE_*} branch:
     * {@link SlabAnchorAttachment#ANCHOR_TYPE}, {@link SlabAnchorAttachment#FROZEN_FLAT_TYPE},
     * {@link SlabAnchorAttachment#LOWERED_SLAB_CARRIER_TYPE},
     * {@link SlabAnchorAttachment#COMPOUND_FULL_BLOCK_ANCHOR_TYPE}).
     *
     * <p>This is the freeze-on-place mesh-staleness fix. The prior implementation called
     * {@code mc.level.setBlocksDirty(pos, current, current)} — but vanilla's
     * {@code ModelManager.requiresRender(a, b)} short-circuits to {@code false} the instant {@code a == b}
     * (BlockStates are interned singletons, so passing the same state twice is reference-equal), making that
     * call a NO-OP. Server-side freeze-on-place ({@code SlabAnchorAttachment.freezeLoweredOnPlace}) records
     * the anchor ~40&nbsp;ms AFTER placement with NO BlockState change — only the attachment (and thus the
     * baked dy) changes — so {@code onAttachedSet(ANCHOR_TYPE)} fires but the old no-op did nothing, leaving
     * the section baked at the pre-anchor height until an unrelated change or Sodium's background sweep
     * eventually rebuilt it (the live-reported "only snaps when a nearby object updates, or after a long
     * delay"). See {@code SlabGeometricRemeshScheduler.anchorAttachmentDirtySectionBox}.
     *
     * <p>Fix: dirty the anchor's own SECTION via the same IMPORTANT-priority path
     * ({@code SlabImportantRemesh.dirtyImportant}) the geometric-remesh mixin and the compound-visible
     * refresh already use, so the section re-bakes to the anchored height within a frame or two of the
     * anchor being set, regardless of whether the BlockState changed. The dirty box comes from the one
     * canonical block→section conversion shared with those paths.
     */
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
