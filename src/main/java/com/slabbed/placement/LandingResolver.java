package com.slabbed.placement;

import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.compat.CompatHooks;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.util.SlabEnsembleCoherence;
import com.slabbed.util.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/**
 * THE LANDING RESOLVER — the pure landing computation of the unified GOES rule
 * ({@code docs/design/GOES-UNIFIED-LANDING-RULE.md} §1.2-1.3): a placement lands on the clicked
 * visible surface. Given the aim (the clicked owner and face) it returns the offset that seats the
 * placed block's family attachment plane exactly on the owner's visible plane — for every owner
 * shape and every depth, on all six faces — computed ONCE at placement and frozen (LAW.md).
 *
 * <p><b>C2-C5 scope</b> ({@code §4.4} rows C2-C5): wired for slabs, ordinary full blocks,
 * reciprocal floor-seated pairs, ordinary object blocks, UP-face AIM-KEYED thin layers, and
 * use-created full-cube contact blocks.
 * NOTE (reviewer amendment A2, disclosed deviation): the design's §1.3.5 occlusion REFUSAL is NOT in
 * C2 — PlacementResolution has no refusal field and this resolver never cancels a placement, so a
 * deep DOWN-face placement can mint a body intersecting an existing visible body until the refusal
 * lands (C3+). The design signature's {@code refusal?} output is deferred with it.
 *
 * <p>Recursion-safe (design R3): {@code ownerVisibleDy} reads the frozen store first and only falls
 * back to the PUBLIC {@link SlabSupport#getYOffset} (never the {@code getYOffsetInner} internals),
 * invoked from the placement context outside any {@code IN_GET_Y_OFFSET} guard. Fluid-blind (design
 * §1.3.7): fluid state is never consulted.
 */
public final class LandingResolver {

    private LandingResolver() {
    }

    /** The item families the resolver authors through C5. */
    public enum Family {
        /** A vanilla slab item (any {@link SlabBlock}). */
        SLAB,
        /** An ordinary opaque full cube (design row 4; excludes powder snow / thin layers / entity blocks). */
        FULL_BLOCK,
        /** A reciprocal DOUBLE_BLOCK_HALF or BED_PART pair owned by C3. */
        PAIRED_FLOOR_SEAT,
        /** An ordinary C4 object block, including partial shapes and block entities. */
        OBJECT,
        /** A C5 thin layer, seated only by a captured UP-face aim. */
        AIM_KEYED_FLOOR_SEAT,
        /** A full-cube block created by use, aligned to the captured contact on all six faces. */
        USE_CREATED_FULL_CUBE_CONTACT,
        /** Air and invalid states. */
        UNSUPPORTED
    }

    /**
     * Test-only compat seam. Terrain Slabs is absent from the headless game-test classpath, so a
     * focused test may stand in for its runtime on-top registry. Null in production.
     */
    public static volatile Predicate<BlockState> compatFinalStateTestOverride = null;

    /** The resolver's decision for a single placement: the height to freeze at {@code targetCell}. */
    public record PlacementResolution(BlockPos targetCell, double landingDy, boolean merge) {
    }

    /** Immutable root aim captured before recursive remaps and vanilla context transformation. */
    public record PlacementAim(
            BlockPos ownerPos,
            BlockState ownerState,
            double ownerVisibleDy,
            Direction clickedFace,
            Vec3 hitLocation,
            boolean replacementSameCell
    ) {
        public PlacementAim {
            ownerPos = ownerPos.immutable();
        }
    }

    public static PlacementAim captureAim(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos ownerPos = context.getClickedPos().immutable();
        BlockState ownerState = level.getBlockState(ownerPos);
        // The owner-depth authority is visibleOwnerDy ALONE — it reads the store first, so a
        // player-placed compat owner answers its recorded seat while factless compat terrain
        // answers flush. Do not re-add a compat pre-guard here: zeroing the owner before the store
        // read is what made every placement aimed at a placed compat slab measure a flush surface.
        double ownerVisibleDy = visibleOwnerDy(level, ownerPos, ownerState);
        return new PlacementAim(
                ownerPos,
                ownerState,
                ownerVisibleDy,
                context.getClickedFace(),
                context.getClickLocation(),
                ownerState.canBeReplaced(new BlockPlaceContext(context)));
    }

    /**
     * Aim reconstruction for a placement whose cell was RELOCATED by the item's own
     * {@code updatePlacementContext} — a walk away from the clicked cell (vanilla scaffolding walks
     * its column and builds at the far end). The relocated context's own hit sits at the destination
     * with the WALK direction as its face, so the walk's SOURCE cell — the destination's neighbour
     * against that face — is the real owner. Feeding that to {@link #resolve} applies the same
     * arithmetic a direct aim on the source would: a flush source yields a flush destination, and a
     * lowered source yields its own recorded seat.
     *
     * <p>The owner-depth read mirrors {@link #captureAim} exactly — both delegate to
     * {@link #visibleOwnerDy} alone. The two sites must keep the SAME authority: the direct-aim
     * path and the relocated capture measuring different depths for the same owner would seat a
     * relocated placement on a height the direct path refuses to use.
     */
    public static PlacementAim captureRelocatedAim(BlockPlaceContext context) {
        Level level = context.getLevel();
        Direction walkFace = context.getClickedFace();
        BlockPos ownerPos = context.getClickedPos().relative(walkFace.getOpposite()).immutable();
        BlockState ownerState = level.getBlockState(ownerPos);
        double ownerVisibleDy = visibleOwnerDy(level, ownerPos, ownerState);
        return new PlacementAim(
                ownerPos,
                ownerState,
                ownerVisibleDy,
                walkFace,
                context.getClickLocation(),
                false);
    }

    /**
     * Classifies the held/placed block into its placement-time resolver family.
     */
    public static Family classify(BlockState placedState) {
        if (placedState == null || placedState.isAir()) {
            return Family.UNSUPPORTED;
        }
        if (placedState.getBlock() instanceof SlabBlock) {
            return Family.SLAB;
        }
        if (placedState.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                || isBedPairState(placedState)) {
            return Family.PAIRED_FLOOR_SEAT;
        }
        if (placedState.getBlock() instanceof PowderSnowBlock) {
            return Family.USE_CREATED_FULL_CUBE_CONTACT;
        }
        if (SlabSupport.isThinTopLayer(placedState)) {
            return Family.AIM_KEYED_FLOOR_SEAT;
        }
        if (placedState.getBlock() instanceof EntityBlock) {
            return Family.OBJECT;
        }
        return placedState.isSolidRender() ? Family.FULL_BLOCK : Family.OBJECT;
    }

    /** A horizontal bed pair is identified by its reciprocal half and facing properties. */
    public static boolean isBedPairState(BlockState state) {
        return state.hasProperty(BlockStateProperties.BED_PART)
                && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING);
    }

    /** Applies while placing a slab on a support. Same-cell merges retain the existing height. */
    public static boolean keepGridHeight(BlockGetter world, BlockState support, Direction face,
                                         BlockPos target, BlockState placed) {
        if (placed.getBlock() instanceof SlabBlock && placed.getValue(SlabBlock.TYPE) == SlabType.DOUBLE) return false;
        SlabbedConfig rules = SlabbedConfig.effective(world);
        if (!rules.adjusts(placed)) return !compatOwnsFinalStateAt(world, target, placed);
        if (face != Direction.UP || !(support.getBlock() instanceof SlabBlock
                || SlabSupport.isTaggedSlab(support))) return false;
        if (placed.getBlock() instanceof SlabBlock) return !rules.automaticSlabStacking();
        return !rules.lowerFullBlocks() && placed.isCollisionShapeFullBlock(world, target);
    }

    /**
     * Conservative state-role classification for admission and hit-validation guards. Placement
     * capture and landing use the positional gate so deferral follows the actual vertical-offset
     * owner at the final cell.
     *
     * <p>A TAGGED SLAB is carved out of the two identity-based exclusions: a slab a player just
     * placed is an ordinary slab whoever registered it (LAW.md clause 2), and the compat mod
     * measurably applies no offset of its own to any slab — its offsets cover only on-top subjects,
     * which the {@code handlesObjectOffset} arm below still owns unconditionally. This gate sits on
     * the placement TRANSACTION, which worldgen cannot forge, so carving the slab shape out here
     * mints facts only for player placements; worldgen compat terrain stays factless and every
     * factless read still falls through to the exclusions it always hit.
     */
    public static boolean compatOwnsFinalState(BlockState state) {
        if (state == null) {
            return false;
        }
        Predicate<BlockState> override = compatFinalStateTestOverride;
        return (override != null && override.test(state))
                || ((CompatHooks.shouldSkipOffset(state) || CompatHooks.shouldSkipSlabSupport(state))
                        && !SlabSupport.isTaggedSlab(state))
                || CompatHooks.terrainSlabsHandlesObjectOffset(state);
    }

    /** Determines the actual offset owner once, at the placement's final cell. */
    public static boolean compatOwnsFinalStateAt(BlockGetter world, BlockPos pos, BlockState state) {
        if (state == null) {
            return false;
        }
        Predicate<BlockState> override = compatFinalStateTestOverride;
        return (override != null && override.test(state))
                || ((CompatHooks.shouldSkipOffset(state) || CompatHooks.shouldSkipSlabSupport(state))
                        && !SlabSupport.isTaggedSlab(state))
                || CompatHooks.terrainSlabsHandlesObjectOffsetAt(world, pos, state);
    }

    /** Landings are halves; this tolerance is exactness, not a fuzzy match. */
    private static final double SEAT_MATCH_EPSILON = 1.0e-9d;

    /**
     * VANILLA_FLOAT seat adjustment for {@code minecraft:flower_pot} (maintainer ruling, 2026-09-06).
     *
     * <p>Vanilla leaves a gap under a pot exactly equal to the distance from its support's visible
     * top plane to the grid floor of the cell above: half a block over a BOTTOM slab, nothing over a
     * full block or a TOP slab. This returns the flush landing plus that gap, so the option
     * reproduces vanilla at grid height AND keeps the same relationship over a lowered support
     * instead of leaving the pot hanging in air. A fixed {@code +0.5} would float a pot above
     * ordinary stone; returning {@code 0.0} would leave a one-to-two block gap over a lowered owner.
     *
     * <p>SCOPE. {@code minecraft:flower_pot} only — not decorated pots, not candles, not the
     * {@code potted_*} variants: those arrive through an in-place block-kind transition, never a
     * placement, and keep the fact the empty pot was given.
     *
     * <p>THE SEAT GUARD is what keeps this off every other face. It adjusts ONLY a landing that
     * actually seats on the block beneath the target. A side-inherited landing (the any-depth ruling,
     * 2026-09-01) and an underside landing do not match the seat expression, so they are returned
     * verbatim: FLOAT changes where a pot RESTS, never where a pot FOLLOWS.
     *
     * <p>PLACEMENT-TIME ONLY. Both callers are inside the placement transaction. Nothing on a read
     * path may call this (LAW.md, LAW 1): flipping the option must not move a pot already placed.
     */
    public static double potSeatAdjustedDy(
            BlockGetter world, BlockPos target, BlockState finalState, double flushDy) {
        if (world == null || target == null || finalState == null
                || !Double.isFinite(flushDy)
                || !finalState.is(Blocks.FLOWER_POT)
                || !SlabbedConfig.effective(world).adjusts(finalState)
                || SlabbedConfig.effective(world).potSeat() != SlabbedConfig.PotSeat.VANILLA_FLOAT) {
            return flushDy;
        }
        BlockPos supportPos = target.below();
        BlockState supportState = world.getBlockState(supportPos);
        if (supportState.isAir()) {
            // Nothing beneath it to keep a gap above: the aim stands.
            return flushDy;
        }
        double seat = supportPos.getY() + visibleOwnerDy(world, supportPos, supportState)
                + topPlaneOffset(supportState) - target.getY();
        if (!Double.isFinite(seat) || Math.abs(flushDy - seat) > SEAT_MATCH_EPSILON) {
            // This landing did not seat on the support below — leave it exactly as aimed.
            return flushDy;
        }
        return flushDy + (1.0d - topPlaneOffset(supportState));
    }

    /**
     * Resolves the landing height for a placement whose target cell vanilla has already chosen
     * (the C2 capture-at-RETURN caller: {@code placedPos} is the filled cell, {@code placedState}
     * its state, {@code clickedFace} the face the player clicked on the owner).
     *
     * <p>Returns {@code null} when the family is not resolver-owned in C2 (caller leaves today's
     * capture untouched).
     */
    public static PlacementResolution resolve(
            BlockGetter world,
            BlockPos placedPos,
            BlockState placedState,
            Direction clickedFace,
            Family family) {
        if (world == null || placedPos == null || placedState == null || clickedFace == null
                || family == Family.UNSUPPORTED) {
            return null;
        }
        if (compatOwnsFinalStateAt(world, placedPos, placedState)) {
            return null;
        }
        if (family == Family.USE_CREATED_FULL_CUBE_CONTACT) {
            // Use-created contact requires the immutable root aim; reconstructing from the final
            // cell cannot preserve same-cell replacement or the player's original contact face.
            return null;
        }
        if (family == Family.AIM_KEYED_FLOOR_SEAT && clickedFace != Direction.UP) {
            return null;
        }

        // Same-cell DOUBLE merge (design §1.3.4 / family row 3): a fresh slab is never DOUBLE, so a
        // DOUBLE placedState means the click merged into the owner's own cell. Re-store the owner's
        // stored dy for the merged state (the value already at this cell), explicitly.
        if (family == Family.SLAB
                && placedState.getBlock() instanceof SlabBlock
                && placedState.hasProperty(SlabBlock.TYPE)
                && placedState.getValue(SlabBlock.TYPE) == SlabType.DOUBLE) {
            double dy = visibleOwnerDy(world, placedPos, placedState);
            return new PlacementResolution(placedPos, dy, true);
        }

        BlockPos ownerPos = placedPos.relative(clickedFace.getOpposite());
        BlockState ownerState = world.getBlockState(ownerPos);
        if (keepGridHeight(world, ownerState, clickedFace, placedPos, placedState)) {
            return new PlacementResolution(placedPos, 0.0d, false);
        }
        double ownerVisibleDy = visibleOwnerDy(world, ownerPos, ownerState);

        double landingDy;
        if (clickedFace == Direction.UP) {
            // §1.3.1 UP face (floor-seated). Lands on the owner's VISIBLE top plane. Includes the A-5
            // TOP-owner+UP precedence: a lowered TOP-type slab owner seats the placement flush on its
            // visible top (rule 1), never a DOUBLE merge (rule 4 is BOTTOM+UP, handled above).
            landingDy = ownerVisibleDy + topPlaneOffset(ownerState) - 1.0;
        } else if (clickedFace == Direction.DOWN) {
            // §1.3.2 DOWN face (hanging / underside). Lands relative to the support's visible bottom.
            landingDy = ownerVisibleDy + bottomPlaneOffset(ownerState);
        } else {
            // §1.3.3 horizontal faces (side attachment). The placed block adopts the owner's frame.
            landingDy = ownerVisibleDy;
        }
        return new PlacementResolution(placedPos, landingDy, false);
    }

    /** C3 resolver using the frozen root aim rather than reconstructing an owner from the target. */
    public static PlacementResolution resolve(
            BlockGetter world,
            PlacementAim aim,
            BlockPos actualTarget,
            BlockState finalState,
            Family family
    ) {
        if (aim == null || actualTarget == null || finalState == null || finalState.isAir()
                || family == Family.UNSUPPORTED
                || compatOwnsFinalStateAt(world, actualTarget, finalState)) {
            return null;
        }
        if ((family == Family.PAIRED_FLOOR_SEAT || family == Family.AIM_KEYED_FLOOR_SEAT)
                && aim.clickedFace() != Direction.UP) {
            return null;
        }
        if (family == Family.SLAB
                && finalState.getBlock() instanceof SlabBlock
                && finalState.hasProperty(SlabBlock.TYPE)
                && finalState.getValue(SlabBlock.TYPE) == SlabType.DOUBLE
                && aim.ownerPos().equals(actualTarget)) {
            return new PlacementResolution(actualTarget, aim.ownerVisibleDy(), true);
        }
        if ((family == Family.AIM_KEYED_FLOOR_SEAT
                || family == Family.USE_CREATED_FULL_CUBE_CONTACT)
                && aim.replacementSameCell()
                && aim.ownerPos().equals(actualTarget)) {
            return new PlacementResolution(actualTarget, aim.ownerVisibleDy(), true);
        }
        // SAME-CELL REPLACEMENT (the remaining families): the clicked owner IS the cell being filled —
        // grass, a fern, one-layer snow being replaced. The owner is the thing being DESTROYED, so its
        // plane can seat nothing; treating it like a clicked neighbour minted a height one whole cell
        // wrong (measured: stone through grass over a bottom slab froze +0.5 in the test config, +1.0
        // shipped, against a correct -0.5), which LAW 1 then preserved. Seat on the REAL support below
        // the cell instead — exactly what the control placement without the plant computes.
        // (The two same-cell merge families above keep the cell's own height on purpose: a second
        // candle or snow layer merges INTO the existing block rather than replacing scenery.)
        if (world != null && aim.ownerPos().equals(actualTarget)) {
            BlockPos supportPos = actualTarget.below();
            BlockState supportState = world.getBlockState(supportPos);
            if (keepGridHeight(world, supportState, Direction.UP, actualTarget, finalState)) {
                return new PlacementResolution(actualTarget, 0.0d, false);
            }
            double supportDy = supportState.isAir() ? 0.0
                    : visibleOwnerDy(world, supportPos, supportState);
            double replacedSeat = supportPos.getY() + supportDy + topPlaneOffset(supportState)
                    - actualTarget.getY();
            return Double.isFinite(replacedSeat)
                    ? new PlacementResolution(actualTarget, replacedSeat, false)
                    : null;
        }
        if (keepGridHeight(world, aim.ownerState(), aim.clickedFace(), actualTarget, finalState)) {
            return new PlacementResolution(actualTarget, 0.0d, false);
        }
        double landingDy;
        if (aim.clickedFace() == Direction.UP) {
            landingDy = aim.ownerPos().getY() + aim.ownerVisibleDy() + topPlaneOffset(aim.ownerState())
                    - actualTarget.getY();
        } else if (aim.clickedFace() == Direction.DOWN) {
            boolean flushTopVerticalChainBridge =
                    finalState.getBlock() instanceof ChainBlock
                            && finalState.hasProperty(BlockStateProperties.AXIS)
                            && finalState.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y
                            && aim.ownerState().getBlock() instanceof SlabBlock
                            && aim.ownerState().getValue(SlabBlock.TYPE) == SlabType.TOP
                            && Double.doubleToRawLongBits(aim.ownerVisibleDy())
                            == Double.doubleToRawLongBits(0.0d)
                            && actualTarget.equals(aim.ownerPos().below());
            // A flush TOP vertical chain intentionally stays at frozen dy=0 so its 24px bridge reaches
            // the support. Lowered chains keep the generic underside formula (for example -2.0 -> -1.5).
            landingDy = flushTopVerticalChainBridge
                    ? 0.0d
                    : clampToUndersideLimit(world, actualTarget, finalState,
                            aim.ownerPos().getY() + aim.ownerVisibleDy() + bottomPlaneOffset(aim.ownerState())
                                    - (actualTarget.getY() + 1.0d));
        } else {
            landingDy = clampToRealSeat(world, actualTarget, finalState,
                    aim.ownerVisibleDy() + aim.ownerPos().getY() - actualTarget.getY());
        }
        return Double.isFinite(landingDy)
                ? new PlacementResolution(actualTarget, landingDy, false)
                : null;
    }

    /**
     * SIDE-arm seat clamp (maintainer ruling, 2026-09-02): the aim is honored to the physical limit
     * of the landing cell — a side-inherited depth may not increase collision-body overlap with the
     * support directly below beyond the same states' vanilla adjacent-cell baseline. The landing is
     * raised in half-steps until the overlap clears, seating it on the REAL surface (flush over a
     * solid full block), at grid height at the latest. Open descent — air below, or a support whose
     * top plane sits at or below the aimed depth — inherits the aim verbatim; that is the any-depth
     * ruling (2026-09-01) and this clamp must never raise it. Placement-time only: this is part of
     * the aim interpretation LAW.md names as the single legitimate geometry consultation, and the
     * clamped value is what gets frozen. Uses the SAME overlap predicate as the translated-occupancy
     * refusal gate so the mint and the gate cannot judge one placement differently; scenes the clamp
     * cannot make physical (e.g. the raised seat collides with a body from above) still refuse there.
     */
    /**
     * Whether the landing cell's real seat admits ANY lowered landing (maintainer ruling,
     * 2026-09-02). The WYSIWYG follow arms only on a lowered aim, so for its consume site
     * "the clamped landing is lowered" reduces to exactly this cell question: a half-step
     * landing that does not survive the seat clamp means the whole transaction seats flush,
     * and the freeze verdict must agree with the flush fact the capture stores — never anchor
     * a landing the clamp raised to grid height.
     */
    public static boolean realSeatAdmitsLowering(BlockGetter world, BlockPos target, BlockState state) {
        return clampToRealSeat(world, target, state, -0.5d) < -1.0e-6d;
    }

    private static double clampToRealSeat(
            BlockGetter world, BlockPos target, BlockState finalState, double aimDy) {
        if (world == null || !Double.isFinite(aimDy) || aimDy >= -1.0e-6d) {
            return aimDy;
        }
        BlockPos belowPos = target.below();
        BlockState belowState = world.getBlockState(belowPos);
        if (belowState.isAir()) {
            return aimDy;
        }
        double belowDy = visibleOwnerDy(world, belowPos, belowState);
        double clamped = aimDy;
        while (clamped < -1.0e-6d
                && SlabEnsembleCoherence.relativeTranslationIncreasesBodyOverlap(
                        belowState, belowPos, belowDy, finalState, target, clamped)) {
            // Never overshoot past grid height: at 0.0 the candidate sits at the vanilla baseline,
            // so the overlap predicate is false by construction and the loop terminates.
            clamped = Math.min(clamped + 0.5d, 0.0d);
        }
        return clamped;
    }

    /**
     * UNDERSIDE clamp (maintainer ruling, 2026-09-20): a DOWN-face landing is honored to the physical
     * limit of the landing cell, exactly as the side-arm seat clamp above honors a side aim. The
     * underside formula seats the placed block's cell ceiling on the owner's visible underside; for a
     * body taller than its own cell (a fence or wall post is 1.5 high), or for a lowered landing over a
     * solid floor, that landing pushes the body into the owner above or the support below, and the
     * translated-occupancy gate then refused the click outright — live: no fence or wall could be
     * placed under any flush TOP slab. The landing is stepped in half-steps TOWARD grid height until
     * neither overlap exceeds the same states' vanilla baseline, grid height at the latest. A body that
     * still collides at 0.0 (a fence under a lowered TOP slab) is left to the gate, which is the honest
     * answer: the clamp never steps PAST grid height in either direction, so it cannot sink a post into
     * a floor or lift one into a ceiling that the aim did not ask for. A hanging body that already fits
     * (lantern, bars, chain) is returned verbatim. Same overlap predicate as the gate, so the mint and
     * the gate cannot judge one placement at two depths. Placement-time only (LAW.md, LAW 1).
     */
    private static double clampToUndersideLimit(
            BlockGetter world, BlockPos target, BlockState finalState, double aimDy) {
        if (world == null || !Double.isFinite(aimDy) || Math.abs(aimDy) <= 1.0e-6d) {
            return aimDy;
        }
        double clamped = aimDy;
        while (Math.abs(clamped) > 1.0e-6d
                && undersideLandingIncreasesOverlap(world, target, finalState, clamped)) {
            // Step toward 0.0 and never overshoot: at grid height the candidate sits at the vanilla
            // baseline, so the overlap predicate is false by construction and the loop terminates.
            clamped = aimDy > 0.0d
                    ? Math.max(clamped - 0.5d, 0.0d)
                    : Math.min(clamped + 0.5d, 0.0d);
        }
        return clamped;
    }

    /** The two vertical neighbours an underside landing can be pushed into: owner above, support below. */
    private static boolean undersideLandingIncreasesOverlap(
            BlockGetter world, BlockPos target, BlockState finalState, double dy) {
        BlockPos abovePos = target.above();
        BlockState aboveState = world.getBlockState(abovePos);
        if (!aboveState.isAir()
                && SlabEnsembleCoherence.relativeTranslationIncreasesBodyOverlap(
                        finalState, target, dy,
                        aboveState, abovePos, visibleOwnerDy(world, abovePos, aboveState))) {
            return true;
        }
        BlockPos belowPos = target.below();
        BlockState belowState = world.getBlockState(belowPos);
        return !belowState.isAir()
                && SlabEnsembleCoherence.relativeTranslationIncreasesBodyOverlap(
                        belowState, belowPos, visibleOwnerDy(world, belowPos, belowState),
                        finalState, target, dy);
    }

    /**
     * The single "how deep is the surface I clicked" authority (design §1.2): the frozen store first,
     * then the PUBLIC live read. The compat exclusion applies only to the FACTLESS fall-through — an
     * owner with a stored fact was player-placed and its recorded seat is the surface, whoever
     * registered the block. Factless compat owners (worldgen terrain) render flush ⇒ 0.0.
     */
    public static double visibleOwnerDy(BlockGetter world, BlockPos ownerPos, BlockState ownerState) {
        if (ownerState == null || ownerState.isAir()) {
            return 0.0;
        }
        double stored = SlabAnchorAttachment.storedPlacementDy(world, ownerPos);
        if (Double.isFinite(stored)) {
            return stored;
        }
        if (CompatHooks.shouldSkipOffset(ownerState)) {
            return 0.0;
        }
        double live = SlabSupport.getYOffset(world, ownerPos, ownerState);
        return Double.isFinite(live) ? live : 0.0;
    }

    /**
     * Visible top-plane offset within the owner's cell: bottom slab 0.5; full / TOP / DOUBLE 1.0.
     *
     * <p>Also the authority for the manual height nudge's support gate: the seat a nudged block may
     * not sink below is the same seat placement computes, by construction rather than by agreement.
     * Do not narrow this back to private.
     */
    public static double topPlaneOffset(BlockState ownerState) {
        if (ownerState.getBlock() instanceof SlabBlock && ownerState.hasProperty(SlabBlock.TYPE)) {
            return ownerState.getValue(SlabBlock.TYPE) == SlabType.BOTTOM ? 0.5 : 1.0;
        }
        return 1.0;
    }

    /**
     * Visible bottom-plane offset within the owner's cell: full / bottom / DOUBLE 0.0; TOP slab 0.5.
     *
     * <p>Also the authority for the manual height nudge's support gate: the seat a nudged block may
     * not sink below is the same seat placement computes, by construction rather than by agreement.
     * Do not narrow this back to private.
     */
    public static double bottomPlaneOffset(BlockState ownerState) {
        if (ownerState.getBlock() instanceof SlabBlock && ownerState.hasProperty(SlabBlock.TYPE)) {
            return ownerState.getValue(SlabBlock.TYPE) == SlabType.TOP ? 0.5 : 0.0;
        }
        return 0.0;
    }
}
