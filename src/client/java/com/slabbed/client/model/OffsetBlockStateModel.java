package com.slabbed.client.model;

import com.slabbed.client.PlacementDyPredictionJournal;

import com.slabbed.Slabbed;
import com.slabbed.util.SlabEnsembleCoherence;
import com.slabbed.util.SlabbedDiagnosticsBridge;
import com.slabbed.util.SlabSupport;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadTransform;
import net.fabricmc.fabric.api.client.renderer.v1.model.FabricBlockStateModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.function.Predicate;

/**
 * Wraps a FabricBlockStateModel to apply a vertical offset to emitted quads.
 */
@SuppressWarnings({"RedundantSuppression", "DataFlowIssue"})
public final class OffsetBlockStateModel implements BlockStateModel {
    private static final boolean CULL_TRACE = Boolean.getBoolean("slabbed.render.offset.cullTrace");
    /** {@code Direction.values()} clones its array on every call; this runs per block per section. */
    private static final Direction[] DIRECTIONS = Direction.values();

    private final BlockStateModel wrapped;
    private final FabricBlockStateModel fabricWrapped;

    public OffsetBlockStateModel(BlockStateModel wrapped) {
        this.wrapped = wrapped;
        this.fabricWrapped = wrapped;
    }

    BlockStateModel unshiftedModel() {
        return wrapped;
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
        wrapped.collectParts(random, parts);
    }

    @Override
    public Material.Baked particleMaterial() {
        return wrapped.particleMaterial();
    }

    @Override
    public int materialFlags() {
        return wrapped.materialFlags();
    }

    @Override
    public void emitQuads(QuadEmitter emitter, BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random,
                          Predicate<Direction> cullTest) {
        // A moving body's reference cell is not the cell it is drawn in. Exactly two renderers build
        // this view: the piston head renderer, whose reference cell is the cell the block came FROM,
        // and the falling-block renderer, whose reference cell is whatever cell the entity currently
        // overlaps. A stored placement height is a fact about a CELL, so it has no meaning on this
        // view; a moving body's height is carried by whoever positions the body — the block-entity
        // dispatcher for a piston body, the entity's own position for a falling block — and applying
        // it a second time here is the double offset (maintainer ruling, 2026-09-06). Do not re-add a
        // dy resolve on this path. The seam and cull work is meaningless here too: this view reports
        // its own state only at its own position and nothing at any other.
        if (slabbed$isMovingBodyView(view)) {
            fabricWrapped.emitQuads(emitter, view, pos, state, random, cullTest);
            return;
        }
        PlacementDyPredictionJournal.beginRenderRead();
        try {
            // Resolve the frozen model dy before deciding whether this chain owns the special bridge.
            // A lowered TOP chain must take the ordinary shifted emitter path; only a flush TOP chain
            // keeps the 24px bridge. DOUBLE retains its existing bridge policy in SlabSupport.
            float dy;
            if (SlabbedDiagnosticsBridge.shouldCaptureModelBake()
                    && SlabbedDiagnosticsBridge.isModelBakeArmed(pos.asLong())) {
                dy = slabbed$modelDyCaptured(view, pos, state);
            } else {
                dy = slabbed$modelDy(view, pos, state);
            }
            // A Y-axis chain hanging under a slab ceiling emits extended geometry so the column connects
            // continuously to the slab (no gap) — the chainable connect rule, distinct from lantern follow.
            // Guarded: its support probe reads pos.above(), which can step outside the render-region border
            // for a block at the section's top edge (26.x throws on OOB) — fall through to normal emission.
            try {
                if (ChainCeilingGeometry.emitIfPresent(fabricWrapped, emitter, view, pos, state, dy, random, cullTest)) {
                    return;
                }
            } catch (IndexOutOfBoundsException outsideRenderRegion) {
                // fall through to the standard offset emission below (also render-region guarded)
            }
            // MODEL_STALE sentinel capture was resolved above for this SUBJECT emission only (a neighbor
            // probe from another section's bake pass recomputes fresh dy and would mask this pos's own
            // mesh as stale), and never the
            // render-region OOB fallback (that 0.0 is a border artifact, not a dy decision — the section
            // re-bakes with fuller bounds a frame later). Gate order is load-bearing (perf contract): one
            // volatile read, then the armed-set binary search, before any other work.
            // DODO / step-face cull: a FLAT block (dy=0) adjacent to a lowered one ALSO owns a step face
            // whose cullFace must be cleared — otherwise the strip the neighbour's -0.5 offset exposes
            // culls into a see-through "ghost window". 26.1.2 previously only wrapped dy!=0 blocks, so the
            // flat side of a lowered-vs-flat seam was left culled. Wrap (clearing cullFace on mismatched-dy
            // faces, no Y shift when dy=0) whenever this block is offset OR any neighbour sits at a
            // different dy. Renderer-agnostic (edits the quad's own cullFace). Port of 1.21.1 clearStepCullFaces.
            // PERF (render-path fix-round F3): ONE seam state per block. It memoises each of the six
            // neighbour dys on first demand and is simultaneously the offset-aware cull predicate, the
            // step-seam probe, and the cull-face-clearing quad transform — three consumers that previously
            // each allocated their own capturing lambda and each re-resolved the same neighbour dy (the
            // per-quad one re-resolving it for every emitted quad). Lazy, so the early-exit behaviour of
            // the step-seam probe and the "dy != 0 short-circuits it entirely" ordering are unchanged.
            SeamState seam = new SeamState(view, pos, state, dy, cullTest);
            // A straight rail whose connected neighbour sits at another seat is drawn on its fitted
            // profile so the two drawn rails meet (RailSlopeGeometry). It takes the section's own emitter
            // and applies the seat itself; false for every other block and for a profile vanilla already
            // draws, which then take the ordinary path below.
            if (RailSlopeGeometry.emitIfFitted(fabricWrapped, emitter, view, pos, state, dy, random, seam)) {
                return;
            }
            if (FenceCeilingGeometry.emitIfConnected(fabricWrapped, emitter, view, pos, state, dy, random, seam)) {
                return;
            }
            boolean stepSeam = dy != 0.0f || seam.anyMismatchedNeighborDy();
            if (stepSeam) {
                // Mesh output may require the backend's own emitter instance. Keep the height
                // transform outside late model processing without substituting that instance.
                emitter.pushTransform(quad -> {
                    if (dy != 0.0f) {
                        for (int vertex = 0; vertex < 4; vertex++) {
                            quad.pos(vertex, quad.x(vertex), quad.y(vertex) + dy, quad.z(vertex));
                        }
                    }
                    return seam.transform(quad);
                });
                try {
                    fabricWrapped.emitQuads(emitter, view, pos, state, random, seam);
                } finally {
                    emitter.popTransform();
                }
            } else {
                fabricWrapped.emitQuads(emitter, view, pos, state, random, seam);
            }
            // Phase 3a band emission PULLED after live rejection (TEST (9), 2026-07-07): BAKE_LOCK_UV
            // derives UVs from vertex positions, and band tops exceed the unit square — the UVs walk off
            // the block's sprite into NEIGHBORING ATLAS SPRITES, painting alien texture strips on every
            // stack. Take-2 must use explicit uv() with V clamped/tiled inside the sprite (see design doc);
            // until then no band is emitted. The plan function + its pins remain.
            // slabbed$emitGapFillBand(emitter, view, pos, dy);
        } finally {
            PlacementDyPredictionJournal.endRenderRead();
        }
    }

    /**
     * Phase 3a (ENSEMBLE_COHERENCE_DESIGN.md, render tiling first tranche): when this block's
     * face-contact pair ABOVE sits higher (the measured GAP class — −1.0 under −0.5 stacks, doors over
     * lowered slabs, hopper columns), emit an additive BAND of this block's side texture spanning the
     * seam, so the visible mid-stack air strip closes. Same philosophy as the chain ceiling bridge:
     * extra geometry, nothing moves, dy laws untouched. Emitted through the SAME dy-shifted emitter, so
     * band-local y ∈ [1, 1+d] lands exactly between the two visual bodies. Vanilla-contact requirement
     * lives in the classifier (a bottom slab's by-design half-gap is never banded); TS pairs are
     * guarded there too. Region-border reads fall back to no band (the section re-bakes with fuller
     * bounds a frame later — same contract as slabbed$modelDy).
     */
    private void slabbed$emitGapFillBand(QuadEmitter out, BlockAndTintGetter view, BlockPos pos, float dy) {
        try {
            BlockPos above = pos.above();
            BlockState aboveState = view.getBlockState(above);
            if (aboveState.isAir()) {
                return;
            }
            double dyAbove = slabbed$neighborModelDy(view, above);
            double d = SlabEnsembleCoherence.gapFillBandHeight(view, pos, dy, dyAbove);
            if (d <= 1.0e-4) {
                return;
            }
            Material.Baked particle = wrapped.particleMaterial();
            if (particle == null) {
                return;
            }
            float top = 1.0f + (float) d;
            for (Direction face : Direction.values()) {
                if (face.getAxis() == Direction.Axis.Y) {
                    continue;
                }
                out.square(face, 0.0f, 1.0f, 1.0f, top, 0.0f);
                out.materialBake(particle, net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView.BAKE_LOCK_UV);
                out.color(-1, -1, -1, -1);
                out.emit();
            }
        } catch (IndexOutOfBoundsException outsideRenderRegion) {
            // no band at the region border; the re-bake with fuller bounds draws it a frame later
        }
    }

    /**
     * The render-intent dy policy, publicly callable so the MODEL_STALE sentinel judges live dy with the
     * SAME function the capture records. C5 retires carpet's separate render courtesy, so model and
     * logical dy now share the stored {@link SlabSupport#getYOffset} authority.
     */
    public static float liveModelDy(BlockAndTintGetter view, BlockPos pos, BlockState state) {
        return slabbed$modelDy(view, pos, state);
    }

    /**
     * The dy this model path actually applies for {@code view} — the single point of truth shared by
     * {@link #emitQuads} and by the moving-body draw-ownership proof, so the two can never disagree
     * about whether the model contributed an offset.
     *
     * <p>A moving body's view carries none: its reference cell is not the cell it is drawn in, so the
     * height belongs to whoever positions the body (maintainer ruling, 2026-09-06).
     */
    public static float appliedModelDy(BlockAndTintGetter view, BlockPos pos, BlockState state) {
        if (slabbed$isMovingBodyView(view)) {
            return 0.0f;
        }
        return slabbed$modelDy(view, pos, state);
    }

    /** True for the render view of a body in motion, whose {@code blockPos} is a reference cell. */
    private static boolean slabbed$isMovingBodyView(BlockAndTintGetter view) {
        return view instanceof MovingBlockRenderState;
    }

    private static float slabbed$modelDy(BlockAndTintGetter view, BlockPos pos, BlockState state) {
        // Render-region crash guard (26.x): on the chunk-meshing thread `view` is a bounds-limited
        // RenderSectionRegion that THROWS (ArrayIndexOutOfBoundsException) on a read outside its border.
        // SlabSupport.getYOffset does wide column-walk + adjacent-column side-support reads that can reach
        // past that border for a block near the region edge, so tesselating ordinary terrain at a region
        // boundary crashed the game. Treat any out-of-bounds read as "no offset" (0); the section recompiles
        // with fuller bounds once neighbouring sections load, so the real offset settles a frame later.
        // (Older MC render regions clamped OOB reads to air instead of throwing — a 26.x-specific need.)
        try {
            return slabbed$modelDyUnguarded(view, pos, state);
        } catch (IndexOutOfBoundsException outsideRenderRegion) {
            return 0.0f;
        }
    }

    /** Sentinel-armed twin of {@link #slabbed$modelDy}: identical dy, but records what was baked —
     *  except the OOB fallback, which is deliberately not a recordable dy decision. */
    private static float slabbed$modelDyCaptured(BlockAndTintGetter view, BlockPos pos, BlockState state) {
        try {
            float dy = slabbed$modelDyUnguarded(view, pos, state);
            SlabbedDiagnosticsBridge.recordModelBake(pos, dy);
            return dy;
        } catch (IndexOutOfBoundsException outsideRenderRegion) {
            return 0.0f;
        }
    }

    private static float slabbed$modelDyUnguarded(BlockAndTintGetter view, BlockPos pos, BlockState state) {
        float dy = (float) SlabSupport.getYOffset(view, pos, state);
        if (dy == 0.0f) {
            return 0.0f;
        }

        if (state.getBlock() instanceof FenceBlock
                || state.getBlock() instanceof WallBlock
                || state.getBlock() instanceof IronBarsBlock) {
            if (!SlabSupport.isBeta35FenceWallVariantContactObject(state)) {
                return 0.0f;
            }
        }
        return dy;
    }

    /**
     * Neighbour model dy, bounds-safe for the render region. The neighbour's own block read can be the
     * first thing to step outside the region border, so guard it here too (slabbed$modelDy guards the
     * deeper resolver walk). Returns 0 (no offset) for an out-of-bounds neighbour.
     */
    private static float slabbed$neighborModelDy(BlockAndTintGetter view, BlockPos neighborPos) {
        try {
            return slabbed$modelDy(view, neighborPos, view.getBlockState(neighborPos));
        } catch (IndexOutOfBoundsException outsideRenderRegion) {
            return 0.0f;
        }
    }

    /**
     * Per-block, per-emission neighbour-dy state (fix-round F3). Not thread-safe and not reused: one
     * instance lives for exactly one {@link #emitQuads} call on one mesh worker thread, and the render
     * view it reads is immutable for the duration of a section compile — which is why memoising a
     * neighbour's dy cannot change any answer relative to resolving it afresh at each of the three
     * consumers.
     *
     * <p>As {@link Predicate}: the offset-aware cull test — a face whose neighbour sits at a different
     * model dy is never culled (its step strip is exposed), otherwise vanilla decides.
     *
     * <p>As {@link QuadTransform}: the DODO step-face fix — clear the {@code cullFace} of a quad facing
     * a mismatched neighbour (keeping it as the nominal face) so the strip the neighbour's offset
     * exposes is not culled into a see-through ghost window.
     */
    private static final class SeamState implements Predicate<Direction>, QuadTransform {
        private final BlockAndTintGetter view;
        private final BlockPos pos;
        private final BlockState state;
        private final float dy;
        private final Predicate<Direction> cullTest;
        /** Two 6-bit masks instead of a float array: only the mismatch verdict is ever consumed, and
         *  the trace path (off by default) is the sole reader of the dy value itself. */
        private int resolvedMask;
        private int mismatchMask;

        SeamState(BlockAndTintGetter view, BlockPos pos, BlockState state, float dy,
                  Predicate<Direction> cullTest) {
            this.view = view;
            this.pos = pos;
            this.state = state;
            this.dy = dy;
            this.cullTest = cullTest;
        }

        /** True if ANY of the 6 neighbours sits at a different model dy than this block (a lowered-vs-
         *  flat step seam). Exits on the first mismatch, so a seam block resolves only what it must. */
        boolean anyMismatchedNeighborDy() {
            for (Direction direction : DIRECTIONS) {
                if (mismatched(direction)) {
                    return true;
                }
            }
            return false;
        }

        private boolean mismatched(Direction direction) {
            int bit = 1 << direction.ordinal();
            if ((resolvedMask & bit) == 0) {
                float resolved = slabbed$neighborModelDy(view, pos.relative(direction));
                resolvedMask |= bit;
                if (Math.abs(resolved - dy) > 1.0e-6f) {
                    mismatchMask |= bit;
                }
            }
            return (mismatchMask & bit) != 0;
        }

        @Override
        public boolean test(Direction direction) {
            if (direction == null || cullTest == null) {
                return false;
            }
            if (mismatched(direction)) {
                if (CULL_TRACE) {
                    BlockPos neighborPos = pos.relative(direction);
                    // Trace-only re-read: the value is identical (the view is immutable for the
                    // section compile), and keeping it out of the steady-state path costs nothing.
                    float neighborDy = slabbed$neighborModelDy(view, neighborPos);
                    BlockState neighborState;
                    try {
                        neighborState = view.getBlockState(neighborPos);
                    } catch (IndexOutOfBoundsException outsideRenderRegion) {
                        neighborState = null;
                    }
                    boolean vanillaCull = cullTest.test(direction);
                    slabbed$traceCullDecision(pos, direction, dy, neighborPos,
                            neighborDy, state, neighborState, vanillaCull);
                }
                return false;
            }
            return cullTest.test(direction);
        }

        @Override
        public boolean transform(MutableQuadView quad) {
            Direction cullFace = quad.cullFace();
            if (cullFace != null && mismatched(cullFace)) {
                if (Float.isFinite(dy) && Math.abs(dy + 0.5f) <= 1.0e-6f
                        && cullFace.getAxis() != Direction.Axis.Y
                        && !Minecraft.getInstance().options.ambientOcclusion().get()) {
                    ExposedStepFlatLighting.apply(view, pos, state, dy, cullFace, quad, () -> {
                        BlockPos neighborPos = pos.relative(cullFace);
                        return slabbed$modelDyUnguarded(view, neighborPos, view.getBlockState(neighborPos));
                    });
                }
                quad.cullFace(null);
                quad.nominalFace(cullFace);
            }
            return true;
        }
    }

    private static void slabbed$traceCullDecision(
            BlockPos pos,
            Direction direction,
            float dy,
            BlockPos neighborPos,
            float neighborDy,
            BlockState state,
            BlockState neighborState,
            boolean vanillaCull
    ) {
        Slabbed.LOGGER.info("[slabbed.render.offset.cullTrace] dyMismatch pos={} state={} face={} dy={} neighborPos={} neighborState={} neighborDy={} vanillaCull={} forcedCull=false",
                pos.toShortString(), state, direction, dy, neighborPos.toShortString(), neighborState, neighborDy, vanillaCull);
    }
}
