package com.slabbed.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.slabbed.Slabbed;
import com.slabbed.anchor.C3TestPhaseTrace;
import com.slabbed.anchor.PlacementDyOverlay;
import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.compat.CompatHooks;
import com.slabbed.mixed.MixedSlabs;
import com.slabbed.placement.ConnectorPlacementSettle;
import com.slabbed.placement.LandingResolver;
import com.slabbed.util.SlabSupport;
import com.slabbed.util.RuntimeDiagnostics;
import com.slabbed.upgrade.WorldUpgradeRuntimePolicy;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlockState;
import net.minecraft.block.CraftingTableBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.SlabType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.state.property.Properties;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.registry.Registries;
import net.minecraft.util.ActionResult;
import net.minecraft.util.function.BooleanBiFunction;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.World;
import net.minecraft.world.event.GameEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Mixin(BlockItem.class)
public abstract class BlockItemPlacementIntentMixin {

    private static final double LOWERED_VISUAL_BOUNDARY_EPSILON = 1.0e-6d;
    private static final String REPEAT_SEAM_TRACE_OPT_IN = "slabbed.beta4RepeatMergeTrace";
    private static final ThreadLocal<CompoundVisibleSideLowerIntent> COMPOUND_VISIBLE_SIDE_LOWER_INTENT =
            new ThreadLocal<>();
    private static final ThreadLocal<CompoundVisibleSideUpperIntent> COMPOUND_VISIBLE_SIDE_UPPER_INTENT =
            new ThreadLocal<>();
    private static final ThreadLocal<CompoundVisibleSideDoubleIntent> COMPOUND_VISIBLE_SIDE_DOUBLE_INTENT =
            new ThreadLocal<>();
    private static final ThreadLocal<CompoundVisibleOwnerTopIntent> COMPOUND_VISIBLE_OWNER_TOP_INTENT =
            new ThreadLocal<>();

    private record CompoundVisibleSideLowerIntent(BlockPos sourcePos, BlockPos candidatePos) {
    }

    private record CompoundVisibleSideUpperIntent(BlockPos sourcePos, BlockPos candidatePos) {
    }

    private record CompoundVisibleSideDoubleIntent(BlockPos sourcePos, BlockPos candidatePos) {
    }

    private record CompoundVisibleOwnerTopIntent(BlockPos sourcePos, BlockPos candidatePos) {
    }

    // ── C3 placement capture (frozen-dy store, Slice 2b) ────────────────────────────────────
    // ONE frame per vanilla BlockItem.place call. The frame latches the target vanilla actually
    // chose, snapshots the candidate cells BEFORE the write, computes the height exactly once at the
    // stack-consume point, and publishes after place returns — so the store gets one authoritative
    // batch per placement and nothing else on this line ever writes it.
    //
    // The height comes from the LANDING RESOLVER, keyed off an immutable ROOT AIM taken at depth 0 of
    // useOnBlock — before any remap rewrites the context and before vanilla transforms the target —
    // so the number frozen is the one the player aimed at. A frame with no aim (a direct place() call:
    // dispensers, shulker routes, tests) keeps the explicit placement-time reading
    // (SlabSupport#getUnstoredYOffset) at the cell vanilla filled.

    private static final ThreadLocal<Integer> C3_USE_ON_DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<LandingResolver.PlacementAim> C3_ROOT_AIM = new ThreadLocal<>();
    private static final ThreadLocal<Deque<PlacementFrame>> C3_PLACE_FRAMES =
            ThreadLocal.withInitial(ArrayDeque::new);

    private record CellSnapshot(
            BlockState priorState,
            SlabAnchorAttachment.PlacementDyFact priorBacking
    ) {
    }

    private record PendingCapture(Map<BlockPos, Long> rawBitsByPos) {
        private PendingCapture {
            rawBitsByPos = Map.copyOf(rawBitsByPos);
        }
    }

    private static final class PlacementFrame {
        final LandingResolver.PlacementAim rootAim;
        final LinkedHashMap<BlockPos, CellSnapshot> snapshots = new LinkedHashMap<>();
        ItemPlacementContext actualContext;
        BlockState placementState;
        PendingCapture pending;
        boolean actualTargetSeen;
        boolean pendingComputed;
        boolean markerAuthorsCompleted;
        boolean published;

        PlacementFrame(LandingResolver.PlacementAim rootAim) {
            this.rootAim = rootAim;
        }
    }

    private static PlacementFrame slabbed$c3Frame() {
        Deque<PlacementFrame> frames = C3_PLACE_FRAMES.get();
        return frames.isEmpty() ? null : frames.peek();
    }

    /**
     * Freezes the ROOT AIM for one player use, at depth 0 only. Nested {@code useOnBlock} calls (an
     * item re-entering the path with a rewritten context) keep the outermost aim, which is the one the
     * player actually made. Cleared when the outermost call unwinds, so nothing leaks into the next
     * use or onto another thread.
     */
    @WrapMethod(method = "useOnBlock(Lnet/minecraft/item/ItemUsageContext;)Lnet/minecraft/util/ActionResult;")
    private ActionResult slabbed$c3RootAimScope(
            ItemUsageContext context,
            Operation<ActionResult> original
    ) {
        int depth = C3_USE_ON_DEPTH.get();
        if (depth == 0) {
            ActionResult mixed = MixedSlabs.tryCombine((BlockItem) (Object) this, context);
            if (mixed != ActionResult.PASS) return mixed;
            C3_ROOT_AIM.set(LandingResolver.captureAim(context));
        }
        C3_USE_ON_DEPTH.set(depth + 1);
        try {
            return original.call(context);
        } finally {
            int remaining = C3_USE_ON_DEPTH.get() - 1;
            if (remaining <= 0) {
                C3_USE_ON_DEPTH.remove();
                C3_ROOT_AIM.remove();
            } else {
                C3_USE_ON_DEPTH.set(remaining);
            }
        }
    }

    @WrapMethod(method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;")
    private ActionResult slabbed$c3PlaceScope(
            ItemPlacementContext context,
            Operation<ActionResult> original
    ) {
        PlacementFrame frame = new PlacementFrame(C3_ROOT_AIM.get());
        Deque<PlacementFrame> frames = C3_PLACE_FRAMES.get();
        frames.push(frame);
        try {
            ActionResult result = original.call(context);
            if (result != null && result.isAccepted()) {
                if (frame.actualTargetSeen && frame.pendingComputed && frame.markerAuthorsCompleted) {
                    slabbed$c3Publish(frame);
                } else {
                    Slabbed.LOGGER.warn(
                            "[C3] accepted place had incomplete capture state target={} pending={} markers={}",
                            frame.actualTargetSeen, frame.pendingComputed, frame.markerAuthorsCompleted);
                }
            }
            return result;
        } finally {
            frames.pop();
            if (frames.isEmpty()) {
                C3_PLACE_FRAMES.remove();
            }
        }
    }

    /**
     * Latches the target vanilla actually placed into. Scaffolding and other self-transforming items
     * move the clicked position here, and the store must land on the transformed cell, never on the
     * cell the player clicked.
     */
    @WrapOperation(
            method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/item/BlockItem;getPlacementContext(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/item/ItemPlacementContext;")
    )
    private ItemPlacementContext slabbed$c3CaptureActualContext(
            BlockItem instance,
            ItemPlacementContext context,
            Operation<ItemPlacementContext> original
    ) {
        ItemPlacementContext actual = original.call(instance, context);
        PlacementFrame frame = slabbed$c3Frame();
        if (frame != null && actual != null) {
            frame.actualContext = actual;
            frame.actualTargetSeen = true;
        }
        return actual;
    }

    @WrapOperation(
            method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/item/BlockItem;getPlacementState(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/block/BlockState;")
    )
    private BlockState slabbed$c3CapturePlacementState(
            BlockItem instance,
            ItemPlacementContext context,
            Operation<BlockState> original
    ) {
        BlockState placementState = original.call(instance, context);
        PlacementFrame frame = slabbed$c3Frame();
        if (frame != null && placementState != null) {
            frame.actualContext = context;
            frame.actualTargetSeen = true;
            frame.placementState = placementState;
            slabbed$c3SnapshotCandidates(frame, context, placementState);
        }
        return placementState;
    }

    /**
     * The height is computed here, at the block-place game event: the block is in the world, the
     * placement-time markers authored at {@code Block.onPlaced} exist, and {@code place} has not yet
     * returned. Fails CLOSED — any throwable leaves an empty batch, so a capture bug can never author
     * a wrong height.
     *
     * <p>This version consumes the stack with {@code ItemStack.decrement(int)} behind a creative-mode
     * check at the call site, so the consume call is NOT reached for creative players. The game event
     * is emitted unconditionally on every accepted placement and is the last call before that check;
     * hooking anything later would leave creative placements with no recorded height. Do not move
     * this hook back onto the stack consume.
     */
    @WrapOperation(
            method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/World;emitGameEvent(Lnet/minecraft/world/event/GameEvent;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/event/GameEvent$Emitter;)V")
    )
    private void slabbed$c3ComputeBeforeConsume(
            World world,
            GameEvent event,
            BlockPos pos,
            GameEvent.Emitter emitter,
            Operation<Void> original
    ) {
        PlacementFrame frame = slabbed$c3Frame();
        if (frame != null) {
            try {
                slabbed$c3ComputePending(frame);
            } catch (Throwable t) {
                frame.pending = new PendingCapture(Map.of());
                frame.pendingComputed = true;
                Slabbed.LOGGER.warn("[C3] capture computation failed closed", t);
            }
        }
        original.call(world, event, pos, emitter);
    }

    private static void slabbed$c3SnapshotCandidates(
            PlacementFrame frame,
            ItemPlacementContext context,
            BlockState placementState
    ) {
        World world = context.getWorld();
        BlockPos primary = context.getBlockPos().toImmutable();
        ArrayList<BlockPos> positions = new ArrayList<>();
        positions.add(primary);
        if (placementState.contains(Properties.DOUBLE_BLOCK_HALF)) {
            positions.add(primary.up());
            positions.add(primary.down());
        }
        if (placementState.getBlock() instanceof BedBlock
                || placementState.contains(Properties.BED_PART)) {
            positions.add(primary.north());
            positions.add(primary.south());
            positions.add(primary.west());
            positions.add(primary.east());
        }
        for (BlockPos pos : positions) {
            BlockPos immutable = pos.toImmutable();
            frame.snapshots.putIfAbsent(immutable, new CellSnapshot(
                    world.getBlockState(immutable),
                    SlabAnchorAttachment.rawPlacementDyFact(world, immutable)));
        }
    }

    private static void slabbed$c3ComputePending(PlacementFrame frame) {
        frame.pendingComputed = true;
        if (!frame.actualTargetSeen || frame.actualContext == null) {
            frame.pending = new PendingCapture(Map.of());
            return;
        }
        World world = frame.actualContext.getWorld();
        BlockPos primary = frame.actualContext.getBlockPos().toImmutable();
        BlockState finalState = world.getBlockState(primary);
        if (finalState.isAir() || slabbed$c3CompatOwns(finalState)) {
            frame.pending = new PendingCapture(Map.of());
            return;
        }
        List<BlockPos> group = slabbed$c3ValidatedGroup(frame, world, primary, finalState);
        boolean paired = finalState.contains(Properties.DOUBLE_BLOCK_HALF)
                || (finalState.getBlock() instanceof BedBlock
                && finalState.contains(Properties.BED_PART));
        if (paired && group.isEmpty()) {
            frame.pending = new PendingCapture(Map.of());
            Slabbed.LOGGER.warn("[C3] malformed reciprocal pair at {}; publishing no dy", primary);
            return;
        }
        if (group.isEmpty()) {
            group = List.of(primary);
        }

        long rawBits;
        CellSnapshot primarySnapshot = frame.snapshots.get(primary);
        // Same-cell DOUBLE upgrade: a second slab dropped into an occupied single-slab cell is not a
        // new landing, it is the SAME piece growing. Its height was decided when the first slab was
        // placed, so carry those exact bits forward verbatim rather than judging the cell afresh.
        boolean occupiedSingleSlabBecameDouble = finalState.getBlock() instanceof SlabBlock
                && finalState.contains(SlabBlock.TYPE)
                && finalState.get(SlabBlock.TYPE) == SlabType.DOUBLE
                && primarySnapshot != null
                && primarySnapshot.priorState().getBlock() == finalState.getBlock()
                && primarySnapshot.priorState().contains(SlabBlock.TYPE)
                && primarySnapshot.priorState().get(SlabBlock.TYPE) != SlabType.DOUBLE;
        if (occupiedSingleSlabBecameDouble) {
            SlabAnchorAttachment.PlacementDyFact priorBacking = primarySnapshot.priorBacking();
            double priorDy = priorBacking.valueOrNaN();
            if (!priorBacking.present() || !Double.isFinite(priorDy)) {
                // A legacy cell carries NO stored fact: its lowering is answered by the live lanes.
                // Publishing 0.0 here would install a flat fact over that live answer, and because a
                // stored fact outranks the live read the block would rise half a step and stay there
                // for good. LAW 1 forbids that. Publish NOTHING and leave the cell factless, exactly
                // as the declined reciprocal pair below does, so the live lane keeps answering.
                frame.pending = new PendingCapture(Map.of());
                return;
            }
            rawBits = priorBacking.rawBits();
        } else {
            // The landing decision: where the aim says this block goes. A frame with no root aim, or a
            // family the resolver does not own, keeps the explicit placement-time lane reading.
            LandingResolver.Family family = LandingResolver.classify(finalState);
            LandingResolver.PlacementResolution resolution = frame.rootAim == null
                    || family == LandingResolver.Family.UNSUPPORTED
                    ? null
                    : LandingResolver.resolve(world, frame.rootAim, primary, finalState, family);
            if (family == LandingResolver.Family.PAIRED_FLOOR_SEAT && resolution == null) {
                // A reciprocal pair whose aim the resolver declined is not a pair to guess at: publish
                // NOTHING rather than seat two cells from a lane reading that never saw the aim.
                frame.pending = new PendingCapture(Map.of());
                return;
            }
            double dy = resolution == null
                    ? SlabSupport.getUnstoredYOffset(world, primary, finalState)
                    : resolution.landingDy();
            if (resolution == null && LandingResolver.keepGridHeight(world, world.getBlockState(primary.down()),
                    frame.actualContext.getSide() == Direction.UP, finalState)) {
                dy = 0.0d;
            } else {
                dy = LandingResolver.potSeatAdjustedDy(world, primary, finalState, dy);
            }
            if (!Double.isFinite(dy)) {
                frame.pending = new PendingCapture(Map.of());
                return;
            }
            rawBits = Double.doubleToRawLongBits(dy);
        }
        LinkedHashMap<BlockPos, Long> facts = new LinkedHashMap<>();
        for (BlockPos pos : group) {
            facts.put(pos.toImmutable(), rawBits);
        }
        frame.pending = new PendingCapture(facts);
    }

    /**
     * Reciprocal-pair validation for the two vanilla multi-cell families (doors / tall flowers via
     * DOUBLE_BLOCK_HALF, beds via BED_PART). Both halves must be present, be the same block, and name
     * each other; anything else is malformed and publishes nothing at all rather than half a pair.
     * The returned list is sorted by packed position so publication order is deterministic.
     */
    private static List<BlockPos> slabbed$c3ValidatedGroup(
            PlacementFrame frame,
            World world,
            BlockPos primary,
            BlockState state
    ) {
        if (state.contains(Properties.DOUBLE_BLOCK_HALF)) {
            DoubleBlockHalf half = state.get(Properties.DOUBLE_BLOCK_HALF);
            BlockPos partnerPos = half == DoubleBlockHalf.LOWER ? primary.up() : primary.down();
            BlockState partner = world.getBlockState(partnerPos);
            if (!frame.snapshots.containsKey(partnerPos)
                    || partner.getBlock() != state.getBlock()
                    || !partner.contains(Properties.DOUBLE_BLOCK_HALF)
                    || partner.get(Properties.DOUBLE_BLOCK_HALF) == half) {
                return List.of();
            }
            return primary.asLong() <= partnerPos.asLong()
                    ? List.of(primary, partnerPos)
                    : List.of(partnerPos, primary);
        }
        if (state.getBlock() instanceof BedBlock && state.contains(Properties.BED_PART)) {
            BlockPos partnerPos = primary.offset(BedBlock.getOppositePartDirection(state));
            BlockState partner = world.getBlockState(partnerPos);
            // Vanilla creates the head only on the server. A predicted foot still needs the
            // resolved height immediately; the sequence-owned overlay also covers the arriving head.
            // This exception never writes backing facts or relaxes server reciprocal validation.
            CellSnapshot partnerSnapshot = frame.snapshots.get(partnerPos);
            if (world.isClient() && PlacementDyOverlay.currentSequence() >= 0
                    && frame.rootAim != null && state.get(Properties.BED_PART) == BedPart.FOOT
                    && partnerSnapshot != null && partner.isAir()
                    && partnerSnapshot.priorState().isAir()) {
                return primary.asLong() <= partnerPos.asLong()
                        ? List.of(primary, partnerPos) : List.of(partnerPos, primary);
            }
            if (!frame.snapshots.containsKey(partnerPos)
                    || partner.getBlock() != state.getBlock()
                    || !partner.contains(Properties.BED_PART)
                    || partner.get(Properties.BED_PART) == state.get(Properties.BED_PART)
                    || !primary.equals(partnerPos.offset(BedBlock.getOppositePartDirection(partner)))) {
                return List.of();
            }
            return primary.asLong() <= partnerPos.asLong()
                    ? List.of(primary, partnerPos)
                    : List.of(partnerPos, primary);
        }
        return List.of(primary);
    }

    private static void slabbed$c3Publish(PlacementFrame frame) {
        frame.published = true;
        C3TestPhaseTrace.markTestPhase("publish");
        if (frame.pending == null || frame.pending.rawBitsByPos().isEmpty() || frame.actualContext == null) {
            return;
        }
        World world = frame.actualContext.getWorld();
        if (world.isClient()) {
            slabbed$c3InstallPredictionOverlay(frame, world);
            return;
        }
        SlabAnchorAttachment.writePlacementDyBatch(world, frame.pending.rawBitsByPos());
        if (WorldUpgradeRuntimePolicy.authorsModernPlacements(world)) {
            // Ordered, not atomic: the value is published first, then provenance. Client prediction
            // remains authoritative until both synchronized attachments agree.
            SlabAnchorAttachment.markPostPolicyPlacements(world, frame.pending.rawBitsByPos().keySet());
        }
        // The published fact is only now visible to reads. Connector arms (fence/wall/pane) were
        // already decided earlier in this same place() call — at getPlacementState and at the
        // setBlockState-driven neighbour shape update — while this cell still had no fact and read the
        // stable-flat stand-in. Re-run vanilla's own arm derivation for the published cells and their
        // horizontal neighbours so both ends decide from the published height. Heights are untouched;
        // see ConnectorPlacementSettle for the LAW.md reasoning.
        ConnectorPlacementSettle.settlePublishedPlacements(world, frame.pending.rawBitsByPos().keySet());
    }

    /**
     * CLIENT PREDICTION OVERLAY install (Slice 2i). This mixin is in the COMMON config, so the client
     * has just run the identical capture and the identical {@code LandingResolver} the server runs,
     * over the identical aim — the value below is the same function of the same input, not an
     * independent guess. Without it the client renders the fresh block flat until the server's
     * attachment sync lands, and the visible jump is exactly the placement height.
     *
     * <p>THE CLIENT NEVER WRITES THE CHUNK'S PLACEMENT_DY ATTACHMENT. Fabric pushes an attachment to
     * clients only when the SERVER's value changes, so a client-written value would be corrected only
     * by coincidence and, whenever the server refuses the placement, by nothing at all — a permanent
     * orphan fact in that cell. The overlay is separate storage that retires on its own, so refusal
     * self-heals: overlay retires, the read falls through to the backing store, no fact, stable-flat
     * {@code 0.0} — exactly what the server believes.
     *
     * <p>Scoped to vanilla's own predicted action: no sequence in scope means this placement is not a
     * predicted player use (a dispenser route, a test, a direct {@code place} call), and it gets no
     * overlay at all. No aim means no landing was resolved, so there is nothing to predict either.
     */
    private static void slabbed$c3InstallPredictionOverlay(PlacementFrame frame, World world) {
        int sequence = PlacementDyOverlay.currentSequence();
        if (sequence < 0 || frame.rootAim == null) {
            return;
        }
        PlacementDyOverlay.installPredictedPlacement(
                world,
                frame.rootAim.ownerPos(),
                frame.rootAim.clickedFace(),
                sequence,
                frame.pending.rawBitsByPos());
    }

    /**
     * A compat mod that owns a state's own height must own its store entry too — Slabbed publishes no
     * fact for a cell it does not govern.
     */
    private static boolean slabbed$c3CompatOwns(BlockState state) {
        return LandingResolver.compatOwnsFinalState(state);
    }

    private static boolean slabbed$isOrdinaryLoweredFullBlock(ItemUsageContext context, BlockPos pos, BlockState state) {
        return state.isSolidBlock(context.getWorld(), pos)
                && !(state.getBlock() instanceof BlockEntityProvider)
                && !(state.getBlock() instanceof CraftingTableBlock)
                && SlabSupport.getYOffset(context.getWorld(), pos, state) < 0.0d;
    }

    private static boolean slabbed$isLoweredSlab(BlockState state, World world, BlockPos pos) {
        return state.getBlock() instanceof SlabBlock
                && SlabSupport.getYOffset(world, pos, state) < 0.0d;
    }

    private static boolean slabbed$isLoweredBottomSlabUndersideBand(
            ItemUsageContext context,
            BlockPos targetPos,
            BlockState targetState
    ) {
        if (context.getSide().getAxis().isVertical()
                || !(targetState.getBlock() instanceof SlabBlock)
                || !targetState.contains(SlabBlock.TYPE)
                || targetState.get(SlabBlock.TYPE) != SlabType.BOTTOM
                || !targetState.getFluidState().isEmpty()
                || Math.abs(SlabSupport.getYOffset(context.getWorld(), targetPos, targetState) + 0.5d)
                > LOWERED_VISUAL_BOUNDARY_EPSILON) {
            return false;
        }
        double hitY = context.getHitPos().y;
        return hitY >= targetPos.getY() - 0.5d - LOWERED_VISUAL_BOUNDARY_EPSILON
                && hitY <= targetPos.getY() + LOWERED_VISUAL_BOUNDARY_EPSILON;
    }

    private static ItemUsageContext slabbed$remapTrapdoorLoweredBottomSlabUnderside(ItemUsageContext context) {
        BlockPos targetPos = context.getBlockPos();
        BlockState targetState = context.getWorld().getBlockState(targetPos);
        if (!slabbed$isLoweredBottomSlabUndersideBand(context, targetPos, targetState)) {
            return context;
        }
        Vec3d originalHit = context.getHitPos();
        Vec3d remappedHitPos = new Vec3d(
                originalHit.x,
                targetPos.getY() - 0.001d,
                originalHit.z);
        BlockHitResult remappedHit = new BlockHitResult(
                remappedHitPos,
                Direction.DOWN,
                targetPos,
                context.hitsInsideBlock());
        return new ItemUsageContext(
                context.getWorld(),
                context.getPlayer(),
                context.getHand(),
                context.getStack(),
                remappedHit) {
        };
    }

    private static boolean slabbed$isCompoundSideHit(ItemUsageContext context, BlockPos pos, BlockState state) {
        if (context.getSide().getAxis().isVertical()) {
            return false;
        }
        double yOffset = SlabSupport.getYOffset(context.getWorld(), pos, state);
        if (state.getBlock() instanceof SlabBlock) {
            return SlabSupport.isCompoundVisibleSlabLaneOwner(context.getWorld(), pos, state)
                    && Math.abs(yOffset + 1.0d) <= LOWERED_VISUAL_BOUNDARY_EPSILON;
        }
        if (!SlabAnchorAttachment.isCompoundFullBlockAnchor(context.getWorld(), pos)) {
            return false;
        }
        return Math.abs(yOffset + 1.0d) <= LOWERED_VISUAL_BOUNDARY_EPSILON;
    }

    private static boolean slabbed$isCompoundTopHit(ItemUsageContext context, BlockPos pos, BlockState state) {
        if (context.getSide() != Direction.UP
                || state.getBlock() instanceof SlabBlock
                || !SlabAnchorAttachment.isCompoundFullBlockAnchor(context.getWorld(), pos)) {
            return false;
        }
        double yOffset = SlabSupport.getYOffset(context.getWorld(), pos, state);
        return Math.abs(yOffset + 1.0d) <= LOWERED_VISUAL_BOUNDARY_EPSILON;
    }

    private static boolean slabbed$isPersistentLoweredBottomSlabCarrierCandidate(World world, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof SlabBlock)
                || !state.contains(SlabBlock.TYPE)
                || state.get(SlabBlock.TYPE) != SlabType.BOTTOM
                || !state.getFluidState().isEmpty()) {
            return false;
        }
        BlockPos belowPos = pos.down();
        BlockState below = world.getBlockState(belowPos);
        return SlabAnchorAttachment.isLoweredFullBlockSlabCarrierSupport(world, belowPos, below);
    }

    private static boolean slabbed$isCompoundVisibleOwnerTopSlabResult(
            ItemPlacementContext context,
            BlockPos placePos,
            BlockState placedState
    ) {
        if (context.getSide() != Direction.UP
                || !(placedState.getBlock() instanceof SlabBlock)
                || !placedState.contains(SlabBlock.TYPE)
                || placedState.get(SlabBlock.TYPE) != SlabType.BOTTOM
                || !placedState.getFluidState().isEmpty()) {
            return false;
        }
        CompoundVisibleOwnerTopIntent intent = COMPOUND_VISIBLE_OWNER_TOP_INTENT.get();
        return intent != null && placePos.equals(intent.candidatePos());
    }

    private static boolean slabbed$isCompoundVisibleSideLowerSlabResult(
            ItemPlacementContext context,
            BlockPos placePos,
            BlockState placedState
    ) {
        if (context.getSide().getAxis().isVertical()
                || !placedState.isOf(Blocks.STONE_SLAB)
                || !placedState.contains(SlabBlock.TYPE)
                || placedState.get(SlabBlock.TYPE) != SlabType.BOTTOM
                || !placedState.getFluidState().isEmpty()) {
            return false;
        }
        BlockPos sourcePos = placePos.offset(context.getSide().getOpposite());
        BlockState sourceState = context.getWorld().getBlockState(sourcePos);
        CompoundVisibleSideLowerIntent intent = COMPOUND_VISIBLE_SIDE_LOWER_INTENT.get();
        return intent != null
                && sourcePos.equals(intent.sourcePos())
                && placePos.equals(intent.candidatePos())
                && SlabAnchorAttachment.isOrdinaryFullBlockAnchorCandidate(context.getWorld(), sourcePos, sourceState)
                && SlabAnchorAttachment.isCompoundFullBlockAnchor(context.getWorld(), sourcePos)
                && Math.abs(SlabSupport.getYOffset(context.getWorld(), sourcePos, sourceState) + 1.0d)
                <= LOWERED_VISUAL_BOUNDARY_EPSILON;
    }

    private static boolean slabbed$isCompoundVisibleSideUpperSlabResult(
            ItemPlacementContext context,
            BlockPos placePos,
            BlockState placedState
    ) {
        if (context.getSide().getAxis().isVertical()
                || !placedState.isOf(Blocks.STONE_SLAB)
                || !placedState.contains(SlabBlock.TYPE)
                || placedState.get(SlabBlock.TYPE) != SlabType.TOP
                || !placedState.getFluidState().isEmpty()) {
            return false;
        }
        BlockPos sourcePos = placePos.offset(context.getSide().getOpposite());
        BlockState sourceState = context.getWorld().getBlockState(sourcePos);
        CompoundVisibleSideUpperIntent intent = COMPOUND_VISIBLE_SIDE_UPPER_INTENT.get();
        return intent != null
                && sourcePos.equals(intent.sourcePos())
                && placePos.equals(intent.candidatePos())
                && SlabAnchorAttachment.isOrdinaryFullBlockAnchorCandidate(context.getWorld(), sourcePos, sourceState)
                && SlabAnchorAttachment.isCompoundFullBlockAnchor(context.getWorld(), sourcePos)
                && Math.abs(SlabSupport.getYOffset(context.getWorld(), sourcePos, sourceState) + 1.0d)
                <= LOWERED_VISUAL_BOUNDARY_EPSILON;
    }

    private static boolean slabbed$isCompoundVisibleSideDoubleSlabResult(
            ItemPlacementContext context,
            BlockPos placePos,
            BlockState placedState
    ) {
        if (context.getSide().getAxis().isVertical()
                || !placedState.isOf(Blocks.STONE_SLAB)
                || !placedState.contains(SlabBlock.TYPE)
                || placedState.get(SlabBlock.TYPE) != SlabType.DOUBLE
                || !placedState.getFluidState().isEmpty()) {
            return false;
        }
        BlockPos sourcePos = placePos.offset(context.getSide().getOpposite());
        BlockState sourceState = context.getWorld().getBlockState(sourcePos);
        CompoundVisibleSideDoubleIntent intent = COMPOUND_VISIBLE_SIDE_DOUBLE_INTENT.get();
        return intent != null
                && sourcePos.equals(intent.sourcePos())
                && placePos.equals(intent.candidatePos())
                && SlabAnchorAttachment.isOrdinaryFullBlockAnchorCandidate(context.getWorld(), sourcePos, sourceState)
                && SlabAnchorAttachment.isCompoundFullBlockAnchor(context.getWorld(), sourcePos)
                && Math.abs(SlabSupport.getYOffset(context.getWorld(), sourcePos, sourceState) + 1.0d)
                <= LOWERED_VISUAL_BOUNDARY_EPSILON;
    }


    private static SlabType slabbed$getExpectedLoweredSidePlacementType(
            World world,
            BlockPos targetPos,
            BlockState targetState,
            Vec3d hitPos
    ) {
        if (!targetState.contains(SlabBlock.TYPE)) {
            return SlabType.BOTTOM;
        }
        SlabType targetType = targetState.get(SlabBlock.TYPE);
        if (targetType == SlabType.BOTTOM) {
            return SlabType.BOTTOM;
        }
        if (targetType == SlabType.TOP) {
            return SlabType.TOP;
        }
        return SlabType.TOP;
    }

    private static SlabType slabbed$getLoweredDoubleHitIntentType(BlockPos targetPos, Vec3d hitPos) {
        // Lowered DOUBLE occupies [y-0.5, y+0.5]. Its visual half split is at block y.
        double loweredMidY = targetPos.getY();
        boolean exactMid = Math.abs(hitPos.y - loweredMidY) <= LOWERED_VISUAL_BOUNDARY_EPSILON;
        return (hitPos.y < loweredMidY || exactMid) ? SlabType.BOTTOM : SlabType.TOP;
    }

    private static double slabbed$placementYForType(BlockPos targetPos, SlabType expectedType) {
        return targetPos.getY() + (expectedType == SlabType.BOTTOM ? 0.499d : 0.501d);
    }

    private static Vec3d slabbed$hitPosOnFace(BlockPos targetPos, Direction side, Vec3d originalHitPos, double y) {
        double x = originalHitPos.x;
        double z = originalHitPos.z;
        if (side == Direction.EAST) {
            x = targetPos.getX() + 1.0d;
        } else if (side == Direction.WEST) {
            x = targetPos.getX();
        } else if (side == Direction.SOUTH) {
            z = targetPos.getZ() + 1.0d;
        } else if (side == Direction.NORTH) {
            z = targetPos.getZ();
        }
        return new Vec3d(x, y, z);
    }

    private static boolean slabbed$isLoweredSlabFacePlacement(ItemPlacementContext context, BlockState state) {
        if (!(state.getBlock() instanceof SlabBlock)
                || context.getSide().getAxis().isVertical()) {
            return false;
        }
        World world = context.getWorld();
        BlockPos targetPos = context.getBlockPos().offset(context.getSide().getOpposite());
        BlockState targetState = world.getBlockState(targetPos);
        return slabbed$isLoweredSlab(targetState, world, targetPos)
                && state.contains(SlabBlock.TYPE)
                && targetState.contains(SlabBlock.TYPE)
                && SlabSupport.isCompatibleLoweredSlabLane(
                        targetState.get(SlabBlock.TYPE),
                        state.get(SlabBlock.TYPE));
    }

    @Inject(method = "useOnBlock", at = @At("HEAD"), cancellable = true)
    private void slabbed$rejectCompoundSlabSidePlacement(
            ItemUsageContext context,
            CallbackInfoReturnable<ActionResult> cir
    ) {
        BlockItem self = (BlockItem) (Object) this;
        slabbed$traceRepeatPlacementContext("useOnBlock-head", context, context, "head");
        if (!(self.getBlock() instanceof SlabBlock)) {
            return;
        }
        BlockPos targetPos = context.getBlockPos();
        BlockState targetState = context.getWorld().getBlockState(targetPos);
        if (slabbed$isCompoundTopHit(context, targetPos, targetState)) {
            SlabSupport.CompoundSlabRemapDecision remapDecision = SlabSupport.findLegalCompoundSlabRemap(
                    context.getWorld(),
                    targetPos,
                    targetState,
                    context.getSide(),
                    context.getHitPos());
            if (remapDecision.legal()) {
                return;
            }
            cir.setReturnValue(ActionResult.PASS);
            return;
        }
        if (slabbed$isCompoundSideHit(context, targetPos, targetState)) {
            SlabSupport.CompoundSlabRemapDecision remapDecision = SlabSupport.findLegalCompoundSlabRemap(
                    context.getWorld(),
                    targetPos,
                    targetState,
                    context.getSide(),
                    context.getHitPos());
            if (remapDecision.legal()) {
                return;
            }
            cir.setReturnValue(ActionResult.PASS);
        }
    }

    private static final Class<?>[] REMAP_ATTEMPT_PARAM_TYPES = new Class<?>[]{
            ItemUsageContext.class,
            boolean.class,
            boolean.class,
            boolean.class,
            boolean.class,
            boolean.class,
            double.class,
            boolean.class,
            boolean.class,
            String.class,
            Vec3d.class,
            Direction.class,
            String.class
    };

    private static void slabbed$recordRemapAttempt(
            ItemUsageContext context,
            boolean itemIsSlab,
            boolean faceHorizontal,
            boolean targetIsSolid,
            boolean targetHasBlockEntity,
            boolean targetIsCraftingTable,
            double yOffset,
            boolean ordinaryLoweredFullBlockGuard,
            boolean remapped,
            String rejectionReason,
            Vec3d remappedHitPos,
            Direction effectiveSide,
            String hitDescriptor) {
        RuntimeDiagnostics.invoke(
                "recordRemapAttempt",
                REMAP_ATTEMPT_PARAM_TYPES,
                context,
                itemIsSlab,
                faceHorizontal,
                targetIsSolid,
                targetHasBlockEntity,
                targetIsCraftingTable,
                yOffset,
                ordinaryLoweredFullBlockGuard,
                remapped,
                rejectionReason,
                remappedHitPos,
                effectiveSide,
                hitDescriptor);
    }

    private static boolean slabbed$repeatSeamTraceEnabled() {
        return Boolean.getBoolean(REPEAT_SEAM_TRACE_OPT_IN);
    }

    private static void slabbed$traceRepeatPlacementContext(
            String phase,
            ItemUsageContext incoming,
            ItemUsageContext outgoing,
            String decision
    ) {
        if (!slabbed$repeatSeamTraceEnabled() || incoming == null || incoming.getWorld() == null) {
            return;
        }
        World world = incoming.getWorld();
        BlockPos incomingPos = incoming.getBlockPos();
        BlockState incomingState = world.getBlockState(incomingPos);
        BlockPos outgoingPos = outgoing == null ? incomingPos : outgoing.getBlockPos();
        World outgoingWorld = outgoing == null ? world : outgoing.getWorld();
        BlockState outgoingState = outgoingWorld.getBlockState(outgoingPos);
        Slabbed.LOGGER.info("[MAINTAINER_BETA4_REPEAT_SEAM_PLACEMENT_CONTEXT]"
                + " phase=" + phase
                + " side=" + (world.isClient() ? "CLIENT" : "SERVER")
                + " incomingPos=" + incomingPos.toShortString()
                + " incomingFace=" + incoming.getSide()
                + " incomingHit=" + incoming.getHitPos()
                + " incomingState=" + incomingState
                + " incomingDy=" + SlabSupport.getYOffset(world, incomingPos, incomingState)
                + " outgoingPos=" + outgoingPos.toShortString()
                + " outgoingFace=" + (outgoing == null ? "null" : outgoing.getSide())
                + " outgoingHit=" + (outgoing == null ? "null" : outgoing.getHitPos())
                + " outgoingState=" + outgoingState
                + " outgoingDy=" + SlabSupport.getYOffset(outgoingWorld, outgoingPos, outgoingState)
                + " heldItem=" + Registries.ITEM.getId(incoming.getStack().getItem())
                + " decision=" + decision);
        if (phase.contains("exit")) {
            Slabbed.LOGGER.info("[MAINTAINER_BETA4_REPEAT_SEAM_PLACEMENT_EXIT]"
                    + " phase=" + phase
                    + " side=" + (world.isClient() ? "CLIENT" : "SERVER")
                    + " incomingPos=" + incomingPos.toShortString()
                    + " outgoingPos=" + outgoingPos.toShortString()
                    + " decision=" + decision);
        }
    }

    private static void slabbed$traceRepeatFinalization(
            ItemPlacementContext context,
            ActionResult result,
            BlockState placedState
    ) {
        if (!slabbed$repeatSeamTraceEnabled() || context == null || context.getWorld() == null) {
            return;
        }
        World world = context.getWorld();
        BlockPos placePos = context.getBlockPos();
        boolean durableDouble = placedState.getBlock() instanceof SlabBlock
                && placedState.contains(SlabBlock.TYPE)
                && placedState.get(SlabBlock.TYPE) == SlabType.DOUBLE
                && Math.abs(SlabSupport.getYOffset(world, placePos, placedState) + 0.5d)
                <= LOWERED_VISUAL_BOUNDARY_EPSILON;
        Slabbed.LOGGER.info("[MAINTAINER_BETA4_REPEAT_SEAM_PLACEMENT_EXIT]"
                + " phase=finalization-return"
                + " side=" + (world.isClient() ? "CLIENT" : "SERVER")
                + " result=" + result
                + " accepted=" + (result != null && result.isAccepted())
                + " placePos=" + placePos.toShortString()
                + " face=" + context.getSide()
                + " hit=" + context.getHitPos()
                + " placedState=" + placedState
                + " placedDy=" + SlabSupport.getYOffset(world, placePos, placedState)
                + " durableDouble=" + durableDouble
                + " setBlockStateDurable=" + (durableDouble ? "YES" : "NO_OR_NOT_DOUBLE"));
    }

    private static ItemUsageContext slabbed$inspectReturn(
            ItemUsageContext incoming, ItemUsageContext outgoing, String reason
    ) {
        RuntimeDiagnostics.logManualPlacementIntent(incoming, outgoing, reason);
        RuntimeDiagnostics.logInspectIntent(incoming, outgoing, reason);
        return outgoing;
    }

    @Inject(method = "canPlace", at = @At("HEAD"), cancellable = true)
    private void slabbed$allowLoweredSlabLanePlayerOverlap(
            ItemPlacementContext context,
            BlockState state,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (!slabbed$isLoweredSlabFacePlacement(context, state)) {
            return;
        }

        World world = context.getWorld();
        PlayerEntity player = context.getPlayer();
        BlockPos placePos = context.getBlockPos();
        if (player == null
                || !context.canPlace()
                || !state.canPlaceAt(world, placePos)) {
            return;
        }

        ShapeContext shapeContext = ShapeContext.of(player);
        if (world.canPlace(state, placePos, shapeContext)) {
            return;
        }

        VoxelShape placementShape = state.getCollisionShape(world, placePos, shapeContext)
                .offset(placePos.getX(), placePos.getY(), placePos.getZ());
        if (placementShape.isEmpty()) {
            return;
        }

        boolean hitsPlacingPlayer = VoxelShapes.matchesAnywhere(
                placementShape,
                VoxelShapes.cuboid(player.getBoundingBox()),
                BooleanBiFunction.AND);
        if (hitsPlacingPlayer && world.doesNotIntersectEntities(player, placementShape)) {
            cir.setReturnValue(true);
        }
    }

    @ModifyArg(
            method = "useOnBlock",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/item/ItemPlacementContext;<init>(Lnet/minecraft/item/ItemUsageContext;)V"
            )
    )
    private ItemUsageContext slabbed$remapLoweredFullBlockSideHit(ItemUsageContext context) {
        COMPOUND_VISIBLE_SIDE_LOWER_INTENT.remove();
        COMPOUND_VISIBLE_SIDE_UPPER_INTENT.remove();
        COMPOUND_VISIBLE_SIDE_DOUBLE_INTENT.remove();
        COMPOUND_VISIBLE_OWNER_TOP_INTENT.remove();
        BlockItem self = (BlockItem) (Object) this;
        boolean itemIsSlab = self.getBlock() instanceof SlabBlock;
        if (!itemIsSlab) {
            if (self.getBlock() instanceof TrapdoorBlock) {
                ItemUsageContext remappedTrapdoorContext =
                        slabbed$remapTrapdoorLoweredBottomSlabUnderside(context);
                if (remappedTrapdoorContext != context) {
                    slabbed$recordRemapAttempt(
                            context,
                            false,
                            true,
                            false,
                            false,
                            false,
                            SlabSupport.getYOffset(
                                    context.getWorld(),
                                    context.getBlockPos(),
                                    context.getWorld().getBlockState(context.getBlockPos())),
                            false,
                            true,
                            "trapdoor_lowered_bottom_slab_underside",
                            remappedTrapdoorContext.getHitPos(),
                            Direction.DOWN,
                            "trapdoor_lowered_bottom_slab_underside");
                    return slabbed$inspectReturn(
                            context,
                            remappedTrapdoorContext,
                            "trapdoor_lowered_bottom_slab_underside");
                }
            }
            slabbed$recordRemapAttempt(
                    context,
                    false,
                    false,
                    false,
                    false,
                    false,
                    0.0d,
                    false,
                    false,
                    "item_not_slab",
                    null,
                    null,
                    "none");
            return slabbed$inspectReturn(context, context, "item_not_slab");
        }

        Direction originalSide = context.getSide();
        Vec3d originalHitPos = context.getHitPos();
        Direction effectiveSide = originalSide;
        String remapMode = originalSide.getAxis().isHorizontal() ? "horizontal_face" : "top_face";

        BlockPos targetPos = context.getBlockPos();
        BlockState targetState = context.getWorld().getBlockState(targetPos);
        slabbed$traceRepeatPlacementContext("placement-context", context, context,
                "initial targetState=" + targetState
                        + " targetDy=" + SlabSupport.getYOffset(context.getWorld(), targetPos, targetState));
        if (slabbed$isCompoundTopHit(context, targetPos, targetState)) {
            SlabSupport.CompoundSlabRemapDecision remapDecision = SlabSupport.findLegalCompoundSlabRemap(
                    context.getWorld(),
                    targetPos,
                    targetState,
                    originalSide,
                    originalHitPos);
            if (remapDecision.legal()
                    && "COMPOUND_VISIBLE_OWNER_TOP_SLAB".equals(remapDecision.reason())) {
                COMPOUND_VISIBLE_OWNER_TOP_INTENT.set(new CompoundVisibleOwnerTopIntent(
                        remapDecision.sourcePos(),
                        remapDecision.candidatePlacementPos()));
                slabbed$recordRemapAttempt(
                        context,
                        true,
                        false,
                        true,
                        false,
                        false,
                        SlabSupport.getYOffset(context.getWorld(), targetPos, targetState),
                        true,
                        true,
                        remapDecision.reason(),
                        originalHitPos,
                        originalSide,
                        "compound_visible_owner_top_slab");
            }
            return slabbed$inspectReturn(context, context, "compound_visible_owner_top_slab");
        }
        if (slabbed$isCompoundSideHit(context, targetPos, targetState)) {
            SlabSupport.CompoundSlabRemapDecision remapDecision = SlabSupport.findLegalCompoundSlabRemap(
                    context.getWorld(),
                    targetPos,
                    targetState,
                    originalSide,
                    originalHitPos);
            if (!remapDecision.legal()) {
                slabbed$recordRemapAttempt(
                        context,
                        true,
                        originalSide.getAxis().isHorizontal(),
                        targetState.isSolidBlock(context.getWorld(), targetPos),
                        targetState.getBlock() instanceof BlockEntityProvider,
                        targetState.getBlock() instanceof CraftingTableBlock,
                        SlabSupport.getYOffset(context.getWorld(), targetPos, targetState),
                        true,
                        false,
                        remapDecision.reason(),
                        null,
                        originalSide,
                        "compound_slab_remap");
                return slabbed$inspectReturn(context, context, remapDecision.reason());
            }
            if ("COMPOUND_VISIBLE_SIDE_LOWER_SLAB".equals(remapDecision.reason())) {
                COMPOUND_VISIBLE_SIDE_LOWER_INTENT.set(new CompoundVisibleSideLowerIntent(
                        remapDecision.sourcePos(),
                        remapDecision.candidatePlacementPos()));
            } else if ("COMPOUND_VISIBLE_SIDE_UPPER_SLAB".equals(remapDecision.reason())) {
                COMPOUND_VISIBLE_SIDE_UPPER_INTENT.set(new CompoundVisibleSideUpperIntent(
                        remapDecision.sourcePos(),
                        remapDecision.candidatePlacementPos()));
            } else if ("COMPOUND_VISIBLE_SIDE_DOUBLE_SLAB".equals(remapDecision.reason())) {
                COMPOUND_VISIBLE_SIDE_DOUBLE_INTENT.set(new CompoundVisibleSideDoubleIntent(
                        remapDecision.sourcePos(),
                        remapDecision.candidatePlacementPos()));
            }

            double remappedY = slabbed$placementYForType(remapDecision.legalLanePos(), remapDecision.resultType());
            Vec3d remappedHitPos = slabbed$hitPosOnFace(
                    remapDecision.legalLanePos(),
                    originalSide,
                    originalHitPos,
                    remappedY);
            slabbed$recordRemapAttempt(
                    context,
                    true,
                    true,
                    true,
                    false,
                    false,
                    SlabSupport.getYOffset(context.getWorld(), targetPos, targetState),
                    true,
                    true,
                    remapDecision.reason(),
                    remappedHitPos,
                    originalSide,
                    "compound_slab_remap");
            BlockHitResult remappedHit = new BlockHitResult(
                    remappedHitPos,
                    originalSide,
                    remapDecision.legalLanePos(),
                    context.hitsInsideBlock()
            );
            ItemUsageContext remappedContext = new ItemUsageContext(
                    context.getWorld(),
                    context.getPlayer(),
                    context.getHand(),
                    context.getStack(),
                    remappedHit) {
            };
            return slabbed$inspectReturn(context, remappedContext, "compound_slab_legal_lane_remap");
        }
        boolean targetIsSolid = targetState.isSolidBlock(context.getWorld(), targetPos);
        boolean targetIsLoweredSlab = slabbed$isLoweredSlab(targetState, context.getWorld(), targetPos);
        boolean targetSupportsTopMerge = targetState.getBlock() instanceof SlabBlock
                && targetState.get(SlabBlock.TYPE) == SlabType.TOP
                && originalSide == Direction.UP;
        if (targetSupportsTopMerge) {
            effectiveSide = Direction.DOWN;
        }
        boolean faceHorizontal = effectiveSide.getAxis().isHorizontal();
        if (!faceHorizontal && !targetSupportsTopMerge) {
            slabbed$recordRemapAttempt(
                    context,
                    true,
                    false,
                    false,
                    false,
                    false,
                    0.0d,
                    false,
                    false,
                    "face_not_horizontal",
                    null,
                    null,
                    "none");
            slabbed$traceRepeatPlacementContext("placement-exit", context, context,
                    "exit=face_not_horizontal targetSupportsTopMerge=" + targetSupportsTopMerge);
            return slabbed$inspectReturn(context, context, "face_not_horizontal");
        }
        boolean targetHasBlockEntity = targetState.getBlock() instanceof BlockEntityProvider;
        boolean targetIsCraftingTable = targetState.getBlock() instanceof CraftingTableBlock;
        double yOffset = SlabSupport.getYOffset(context.getWorld(), targetPos, targetState);
        boolean ordinaryLoweredFullBlockGuard = targetIsSolid
                && !targetHasBlockEntity
                && !targetIsCraftingTable
                && yOffset < 0.0d;

        if (!targetIsSolid && !targetIsLoweredSlab) {
            slabbed$recordRemapAttempt(
                    context,
                    true,
                    true,
                    false,
                    targetHasBlockEntity,
                    targetIsCraftingTable,
                    yOffset,
                    ordinaryLoweredFullBlockGuard,
                    false,
                    "target_not_solid",
                    null,
                    effectiveSide,
                    remapMode);
            return slabbed$inspectReturn(context, context, "target_not_solid");
        }
        if (targetHasBlockEntity) {
            slabbed$recordRemapAttempt(
                    context,
                    true,
                    true,
                    true,
                    true,
                    targetIsCraftingTable,
                    yOffset,
                    ordinaryLoweredFullBlockGuard,
                    false,
                    "target_has_block_entity",
                    null,
                    effectiveSide,
                    remapMode);
            return slabbed$inspectReturn(context, context, "target_has_block_entity");
        }
        if (targetIsCraftingTable) {
            slabbed$recordRemapAttempt(
                    context,
                    true,
                    true,
                    true,
                    false,
                    true,
                    yOffset,
                    ordinaryLoweredFullBlockGuard,
                    false,
                    "target_is_crafting_table",
                    null,
                    effectiveSide,
                    remapMode);
            return slabbed$inspectReturn(context, context, "target_is_crafting_table");
        }
        if (yOffset >= 0.0d) {
            slabbed$recordRemapAttempt(
                    context,
                    true,
                    true,
                    true,
                    false,
                    false,
                    yOffset,
                    ordinaryLoweredFullBlockGuard,
                    false,
                    "y_offset_not_negative",
                    null,
                    effectiveSide,
                    remapMode);
            return slabbed$inspectReturn(context, context, "y_offset_not_negative");
        }

        BlockPos abovePos = targetPos.up();
        BlockState aboveState = context.getWorld().getBlockState(abovePos);
        boolean upperVisibleHitBelongsToAboveLoweredFullBlock =
                originalHitPos.y >= abovePos.getY()
                        && originalHitPos.y <= abovePos.getY() + 0.5d + LOWERED_VISUAL_BOUNDARY_EPSILON
                        && slabbed$isOrdinaryLoweredFullBlock(context, abovePos, aboveState);
        if (upperVisibleHitBelongsToAboveLoweredFullBlock) {
            targetPos = abovePos;
            targetState = aboveState;
            yOffset = SlabSupport.getYOffset(context.getWorld(), targetPos, targetState);
            ordinaryLoweredFullBlockGuard = true;
        }

        // Resolve legal state intent:
        // - lowered slab target: lane semantics (TOP/BOTTOM/DOUBLE) are source of truth.
        // - full block target: keep legacy geometric intent for 0.5S vs 1S law.
        SlabType expectedType;
        double remappedY;
        if (targetState.getBlock() instanceof SlabBlock) {
            if (originalSide == Direction.UP
                    && targetState.get(SlabBlock.TYPE) == SlabType.TOP) {
                expectedType = SlabType.DOUBLE;
            } else if (targetState.get(SlabBlock.TYPE) == SlabType.DOUBLE
                    && effectiveSide.getAxis().isHorizontal()) {
                expectedType = slabbed$getLoweredDoubleHitIntentType(targetPos, originalHitPos);
            } else {
                expectedType = slabbed$getExpectedLoweredSidePlacementType(
                        context.getWorld(),
                        targetPos,
                        targetState,
                        originalHitPos);
            }
            remappedY = slabbed$placementYForType(targetPos, expectedType);
        } else {
            double loweredVisualMidline = targetPos.getY() + yOffset + 0.5d;
            double loweredVisualUpperBoundary = targetPos.getY() + yOffset + 1.0d;
            boolean exactLoweredVisualBoundary = Math.abs(originalHitPos.y - loweredVisualUpperBoundary)
                    <= LOWERED_VISUAL_BOUNDARY_EPSILON;
            boolean upperHalfIntent = originalHitPos.y >= loweredVisualMidline && !exactLoweredVisualBoundary;
            expectedType = upperHalfIntent ? SlabType.TOP : SlabType.BOTTOM;
            remappedY = slabbed$placementYForType(targetPos, expectedType);
        }
        if (originalSide == Direction.UP && expectedType == SlabType.BOTTOM) {
            remappedY = targetPos.getY() + 0.501d;
        }
        BlockPos remappedBlockPos = targetPos;
        if (targetState.getBlock() instanceof SlabBlock
                && targetState.contains(SlabBlock.TYPE)
                && targetState.get(SlabBlock.TYPE) == SlabType.TOP
                && expectedType == SlabType.BOTTOM
                && effectiveSide.getAxis().isHorizontal()) {
            remappedBlockPos = targetPos.offset(effectiveSide);
        }
        Vec3d remappedHitPos = new Vec3d(originalHitPos.x, remappedY, originalHitPos.z);
        slabbed$recordRemapAttempt(
                context,
                true,
                true,
                true,
                false,
                false,
                yOffset,
                ordinaryLoweredFullBlockGuard,
                true,
                "none",
                remappedHitPos,
                effectiveSide,
                remapMode);
        BlockHitResult remappedHit = new BlockHitResult(
                remappedHitPos,
                effectiveSide,
                remappedBlockPos,
                context.hitsInsideBlock()
        );

        ItemUsageContext remappedContext = new ItemUsageContext(context.getWorld(), context.getPlayer(), context.getHand(), context.getStack(), remappedHit) {
        };
        slabbed$traceRepeatPlacementContext("placement-exit", context, remappedContext,
                "exit=remapped expectedType=" + expectedType + " remappedY=" + remappedY);
        return slabbed$inspectReturn(context, remappedContext, "remapped");
    }

    /**
     * C3 ordering gate. The legacy marker authors below are the LAST writers that run inside vanilla
     * {@code place} (the rest run earlier, at {@code Block.onPlaced}); the placement fact must not be
     * published until every one of them has finished, or the store would freeze a height taken before
     * the markers that decide it exist. Reaching this method's end IS that completion signal, so the
     * legacy body is called from here and the latch is set in a {@code finally} — an author throwing
     * must not leave the frame looking complete-and-silent.
     */
    @Inject(method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;",
            at = @At("RETURN"))
    private void slabbed$c3RunLegacyMarkerAuthors(
            ItemPlacementContext context,
            CallbackInfoReturnable<net.minecraft.util.ActionResult> cir
    ) {
        PlacementFrame frame = slabbed$c3Frame();
        ItemPlacementContext actualContext = frame == null || frame.actualContext == null
                ? context
                : frame.actualContext;
        try {
            slabbed$anchorLoweredFullBlockSidePlacement(actualContext, cir);
        } finally {
            C3TestPhaseTrace.markTestPhase("markers_complete");
            if (frame != null) {
                frame.markerAuthorsCompleted = true;
            }
        }
    }

    private void slabbed$anchorLoweredFullBlockSidePlacement(
            ItemPlacementContext context,
            CallbackInfoReturnable<net.minecraft.util.ActionResult> cir
    ) {
        BlockItem self = (BlockItem) (Object) this;
        boolean heldIsSlab = self.getBlock() instanceof SlabBlock;
        if (!cir.getReturnValue().isAccepted()) {
            RuntimeDiagnostics.recordPlace(
                    "finalization-return",
                    Registries.ITEM.getId(self),
                    heldIsSlab,
                    context,
                    cir.getReturnValue(),
                    "anchorFinalization=skipped_result_not_accepted");
            RuntimeDiagnostics.recordCompoundFinalization(
                    "finalization-return",
                    Registries.ITEM.getId(self),
                    heldIsSlab,
                    context,
                    cir.getReturnValue(),
                    "skipped_result_not_accepted",
                    context.getBlockPos().offset(context.getSide().getOpposite()),
                    false,
                    false,
                    false,
                    false,
                    "placement_result_not_accepted");
            return;
        }

        World world = context.getWorld();
        BlockPos placePos = context.getBlockPos();
        BlockState placedState = world.getBlockState(placePos);
        slabbed$traceRepeatFinalization(context, cir.getReturnValue(), placedState);
        if (heldIsSlab) {
            if (slabbed$isCompoundVisibleSideLowerSlabResult(context, placePos, placedState)) {
                BlockPos sourcePos = placePos.offset(context.getSide().getOpposite());
                BlockState sourceState = world.getBlockState(sourcePos);
                boolean markerBefore = SlabAnchorAttachment.isCompoundVisibleSideLowerSlab(world, placePos,
                        placedState);
                SlabAnchorAttachment.addCompoundVisibleSideLowerSlab(world, placePos, placedState, sourcePos,
                        sourceState);
                boolean markerAfter = SlabAnchorAttachment.isCompoundVisibleSideLowerSlab(world, placePos,
                        placedState);
                RuntimeDiagnostics.recordPlace(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        true,
                        context,
                        cir.getReturnValue(),
                        "anchorFinalization=ran_compound_visible_side_lower_slab markerBefore="
                                + markerBefore
                                + " markerAfter=" + markerAfter
                                + " sourcePos=" + sourcePos.toShortString()
                                + " sourceDy=" + SlabSupport.getYOffset(world, sourcePos, sourceState));
                RuntimeDiagnostics.recordCompoundFinalization(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        true,
                        context,
                        cir.getReturnValue(),
                        "ran_compound_visible_side_lower_slab",
                        sourcePos,
                        markerBefore,
                        markerAfter,
                        false,
                        false,
                        "COMPOUND_VISIBLE_SIDE_LOWER_SLAB");
            } else if (slabbed$isCompoundVisibleSideUpperSlabResult(context, placePos, placedState)) {
                BlockPos sourcePos = placePos.offset(context.getSide().getOpposite());
                BlockState sourceState = world.getBlockState(sourcePos);
                boolean markerBefore = SlabAnchorAttachment.isCompoundVisibleSideUpperSlab(world, placePos,
                        placedState);
                SlabAnchorAttachment.addCompoundVisibleSideUpperSlab(world, placePos, placedState, sourcePos,
                        sourceState);
                boolean markerAfter = SlabAnchorAttachment.isCompoundVisibleSideUpperSlab(world, placePos,
                        placedState);
                RuntimeDiagnostics.recordPlace(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        true,
                        context,
                        cir.getReturnValue(),
                        "anchorFinalization=ran_compound_visible_side_upper_slab markerBefore="
                                + markerBefore
                                + " markerAfter=" + markerAfter
                                + " sourcePos=" + sourcePos.toShortString()
                                + " sourceDy=" + SlabSupport.getYOffset(world, sourcePos, sourceState));
                RuntimeDiagnostics.recordCompoundFinalization(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        true,
                        context,
                        cir.getReturnValue(),
                        "ran_compound_visible_side_upper_slab",
                        sourcePos,
                        markerBefore,
                        markerAfter,
                        false,
                        false,
                        "COMPOUND_VISIBLE_SIDE_UPPER_SLAB");
            } else if (slabbed$isCompoundVisibleSideDoubleSlabResult(context, placePos, placedState)) {
                BlockPos sourcePos = placePos.offset(context.getSide().getOpposite());
                BlockState sourceState = world.getBlockState(sourcePos);
                boolean markerBefore = SlabAnchorAttachment.isCompoundVisibleSideDoubleSlab(world, placePos,
                        placedState);
                SlabAnchorAttachment.addCompoundVisibleSideDoubleSlab(world, placePos, placedState, sourcePos,
                        sourceState);
                boolean markerAfter = SlabAnchorAttachment.isCompoundVisibleSideDoubleSlab(world, placePos,
                        placedState);
                RuntimeDiagnostics.recordPlace(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        true,
                        context,
                        cir.getReturnValue(),
                        "anchorFinalization=ran_compound_visible_side_double_slab markerBefore="
                                + markerBefore
                                + " markerAfter=" + markerAfter
                                + " sourcePos=" + sourcePos.toShortString()
                                + " sourceDy=" + SlabSupport.getYOffset(world, sourcePos, sourceState));
                RuntimeDiagnostics.recordCompoundFinalization(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        true,
                        context,
                        cir.getReturnValue(),
                        "ran_compound_visible_side_double_slab",
                        sourcePos,
                        markerBefore,
                        markerAfter,
                        false,
                        false,
                        "COMPOUND_VISIBLE_SIDE_DOUBLE_SLAB");
            } else if (slabbed$isCompoundVisibleOwnerTopSlabResult(context, placePos, placedState)) {
                BlockPos sourcePos = placePos.down();
                BlockState sourceState = world.getBlockState(sourcePos);
                boolean markerBefore = SlabAnchorAttachment.isCompoundVisibleOwnerTopSlab(world, placePos,
                        placedState);
                SlabAnchorAttachment.addCompoundVisibleOwnerTopSlab(world, placePos, placedState, sourcePos,
                        sourceState);
                boolean markerAfter = SlabAnchorAttachment.isCompoundVisibleOwnerTopSlab(world, placePos,
                        placedState);
                RuntimeDiagnostics.recordPlace(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        true,
                        context,
                        cir.getReturnValue(),
                        "anchorFinalization=ran_compound_visible_owner_top_slab markerBefore="
                                + markerBefore
                                + " markerAfter=" + markerAfter
                                + " sourcePos=" + sourcePos.toShortString()
                                + " sourceDy=" + SlabSupport.getYOffset(world, sourcePos, sourceState));
                RuntimeDiagnostics.recordCompoundFinalization(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        true,
                        context,
                        cir.getReturnValue(),
                        "ran_compound_visible_owner_top_slab",
                        sourcePos,
                        markerBefore,
                        markerAfter,
                        false,
                        false,
                        "COMPOUND_VISIBLE_OWNER_TOP_SLAB");
            } else if (slabbed$isPersistentLoweredBottomSlabCarrierCandidate(world, placePos, placedState)) {
                boolean compoundBefore = SlabAnchorAttachment.isCompoundFullBlockAnchor(world, placePos);
                boolean persistentBefore = SlabAnchorAttachment.isAnchored(world, placePos);
                SlabAnchorAttachment.updatePersistentLoweredSlabCarrier(world, placePos, placedState);
                boolean compoundAfter = SlabAnchorAttachment.isCompoundFullBlockAnchor(world, placePos);
                boolean persistentAfter = SlabAnchorAttachment.isAnchored(world, placePos);
                RuntimeDiagnostics.recordPlace(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        true,
                        context,
                        cir.getReturnValue(),
                        "anchorFinalization=ran_update_persistent_lowered_slab_carrier carrierAfter="
                                + SlabAnchorAttachment.isPersistentLoweredSlabCarrier(world, placePos, placedState));
                RuntimeDiagnostics.recordCompoundFinalization(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        true,
                        context,
                        cir.getReturnValue(),
                        "ran_update_persistent_lowered_slab_carrier",
                        placePos.down(),
                        compoundBefore,
                        compoundAfter,
                        persistentBefore,
                        persistentAfter,
                        "held_slab_persistent_bottom_carrier_candidate");
            } else {
                RuntimeDiagnostics.recordPlace(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        true,
                        context,
                        cir.getReturnValue(),
                        "anchorFinalization=skipped_slab_not_persistent_carrier_candidate");
                RuntimeDiagnostics.recordCompoundFinalization(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        true,
                        context,
                        cir.getReturnValue(),
                        "rejected_compound_slab_side",
                        placePos.offset(context.getSide().getOpposite()),
                        SlabAnchorAttachment.isCompoundFullBlockAnchor(world, placePos),
                        SlabAnchorAttachment.isCompoundFullBlockAnchor(world, placePos),
                        SlabAnchorAttachment.isAnchored(world, placePos),
                        SlabAnchorAttachment.isAnchored(world, placePos),
                        "held_slab_not_persistent_bottom_carrier_candidate");
            }
            COMPOUND_VISIBLE_SIDE_LOWER_INTENT.remove();
            COMPOUND_VISIBLE_SIDE_UPPER_INTENT.remove();
            COMPOUND_VISIBLE_SIDE_DOUBLE_INTENT.remove();
            COMPOUND_VISIBLE_OWNER_TOP_INTENT.remove();
            return;
        }

        if (context.getSide() == Direction.UP) {
            BlockPos sourcePos = placePos.down();
            BlockState sourceState = world.getBlockState(sourcePos);
            boolean anchorBefore = SlabAnchorAttachment.isAnchored(world, placePos);
            boolean compoundBefore = SlabAnchorAttachment.isCompoundFullBlockAnchor(world, placePos);
            SlabAnchorAttachment.addTopOfCompoundFullAnchor(world, placePos, placedState, sourcePos, sourceState);
            boolean anchorAfter = SlabAnchorAttachment.isAnchored(world, placePos);
            boolean compoundAnchorAfter = SlabAnchorAttachment.isCompoundFullBlockAnchor(world, placePos);
            if (compoundAnchorAfter) {
                RuntimeDiagnostics.recordPlace(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        false,
                        context,
                        cir.getReturnValue(),
                        "anchorFinalization=ran_top_of_compound_full_anchor anchorBefore="
                                + anchorBefore
                                + " anchorAfter=" + anchorAfter
                                + " compoundAnchorAfter=" + compoundAnchorAfter
                                + " sourcePos=" + sourcePos.toShortString()
                                + " sourceDy=" + SlabSupport.getYOffset(world, sourcePos, sourceState));
                RuntimeDiagnostics.recordCompoundFinalization(
                        "finalization-return",
                        Registries.ITEM.getId(self),
                        false,
                        context,
                        cir.getReturnValue(),
                        "ran_top_of_compound_full_anchor",
                        sourcePos,
                        compoundBefore,
                        compoundAnchorAfter,
                        anchorBefore,
                        anchorAfter,
                        "top_of_compound_full_anchor_attempt");
                return;
            }
        }

        if (context.getSide().getAxis().isVertical()) {
            RuntimeDiagnostics.recordPlace(
                    "finalization-return",
                    Registries.ITEM.getId(self),
                    false,
                    context,
                    cir.getReturnValue(),
                    "anchorFinalization=skipped_vertical_face");
            RuntimeDiagnostics.recordCompoundFinalization(
                    "finalization-return",
                    Registries.ITEM.getId(self),
                    false,
                    context,
                    cir.getReturnValue(),
                    "skipped_vertical_face",
                    placePos.down(),
                    SlabAnchorAttachment.isCompoundFullBlockAnchor(world, placePos),
                    SlabAnchorAttachment.isCompoundFullBlockAnchor(world, placePos),
                    SlabAnchorAttachment.isAnchored(world, placePos),
                    SlabAnchorAttachment.isAnchored(world, placePos),
                    "vertical_face_not_side_finalization");
            return;
        }

        if (!SlabAnchorAttachment.isOrdinaryFullBlockAnchorCandidate(world, placePos, placedState)) {
            RuntimeDiagnostics.recordPlace(
                    "finalization-return",
                    Registries.ITEM.getId(self),
                    false,
                    context,
                    cir.getReturnValue(),
                    "anchorFinalization=skipped_not_ordinary_full_block_anchor_candidate");
            RuntimeDiagnostics.recordCompoundFinalization(
                    "finalization-return",
                    Registries.ITEM.getId(self),
                    false,
                    context,
                    cir.getReturnValue(),
                    "skipped_not_ordinary_full_block_anchor_candidate",
                    placePos.offset(context.getSide().getOpposite()),
                    SlabAnchorAttachment.isCompoundFullBlockAnchor(world, placePos),
                    SlabAnchorAttachment.isCompoundFullBlockAnchor(world, placePos),
                    SlabAnchorAttachment.isAnchored(world, placePos),
                    SlabAnchorAttachment.isAnchored(world, placePos),
                    "placed_state_not_ordinary_full_block_anchor_candidate");
            return;
        }

        BlockPos sourcePos = placePos.offset(context.getSide().getOpposite());
        BlockState sourceState = world.getBlockState(sourcePos);
        boolean anchorBefore = SlabAnchorAttachment.isAnchored(world, placePos);
        boolean compoundBefore = SlabAnchorAttachment.isCompoundFullBlockAnchor(world, placePos);
        SlabAnchorAttachment.addSideAdjacentLoweredFullAnchor(world, placePos, placedState, sourcePos, sourceState);
        boolean anchorAfter = SlabAnchorAttachment.isAnchored(world, placePos);
        boolean compoundAfter = SlabAnchorAttachment.isCompoundFullBlockAnchor(world, placePos);
        RuntimeDiagnostics.recordPlace(
                "finalization-return",
                Registries.ITEM.getId(self),
                false,
                context,
                cir.getReturnValue(),
                "anchorFinalization=ran_side_adjacent_lowered_full_anchor anchorBefore="
                        + anchorBefore
                        + " anchorAfter=" + anchorAfter
                        + " sourcePos=" + sourcePos.toShortString()
                        + " sourceDy=" + SlabSupport.getYOffset(world, sourcePos, sourceState));
        RuntimeDiagnostics.recordCompoundFinalization(
                "finalization-return",
                Registries.ITEM.getId(self),
                false,
                context,
                cir.getReturnValue(),
                compoundAfter ? "ran_side_adjacent_compound_full_anchor" : "ran_side_adjacent_lowered_full_anchor",
                sourcePos,
                compoundBefore,
                compoundAfter,
                anchorBefore,
                anchorAfter,
                "side_adjacent_lowered_full_anchor_attempt");
    }
}
