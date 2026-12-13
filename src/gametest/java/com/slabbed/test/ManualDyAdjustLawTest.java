package com.slabbed.test;

import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.network.ManualDyAdjustServer;
import com.slabbed.util.ManualDyEnvelope;
import net.minecraft.test.GameTest;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.test.TestContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.OperatorEntry;
import net.minecraft.server.PlayerManager;
import net.minecraft.util.Hand;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.world.GameMode;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.HorizontalConnectingBlock;
import net.minecraft.block.BlockState;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Vec3d;

import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;

/**
 * The manual height nudge, asserted against the REAL handler decisions.
 *
 * <p><b>VENUE (read before adding a row).</b> This JVM runs with the frozen store OFF, so
 * {@code SlabSupport.getYOffset} does NOT consult the store here — it falls through to the geometric
 * lanes. A row that asserts on {@code getYOffset} after a nudge measures those lanes, not this
 * feature, and would be green for the wrong reason. Every row below asserts on
 * {@code SlabAnchorAttachment.rawPlacementDyFact}, which contains no frozen-flag check. The two rows
 * that genuinely need the frozen read — the connector-settle row and the feedback-string row — flip
 * the flag in-process and restore it in a finally, the way the other law tests and the frozen scene
 * fixture do.
 *
 * <p><b>Mock players.</b> {@code makeMockServerPlayer} builds a server player directly, with no
 * connection — so no row may call anything that touches that connection. In particular
 * {@code sendSystemMessage} and the three-argument {@code snapTo} both dereference it, so rows call
 * {@code ManualDyAdjustServer.apply} / {@code describe} and never the notification step, and position
 * mocks with {@code snapTo(Vec3, float, float)}, which is not overridden. Every row positions its
 * mock beside its subject, because the default position would otherwise silently turn the row into a
 * range refusal.
 *
 * <p><b>Rate limit.</b> The handler allows one adjust per player per tick and a row body runs inside a
 * single tick, so any row that nudges twice uses a second mock — each mock has its own identity.
 */
public final class ManualDyAdjustLawTest {

    private static final double EPS = 1.0e-9d;

    // ── fixtures ────────────────────────────────────────────────────────────

    private static ServerPlayerEntity mock(TestContext h, GameMode type) {
        ServerWorld world = h.getWorld();
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                new GameProfile(UUID.randomUUID(), "height-test-player"), SyncedClientOptions.createDefault()) {
            @Override
            public boolean isCreative() {
                return type == GameMode.CREATIVE;
            }
        };
        type.setAbilities(player.getAbilities());
        return player;
    }

    /** A mock standing one cell to the east of {@code subject}, comfortably inside interaction range. */
    private static ServerPlayerEntity aimer(TestContext h, GameMode type, BlockPos subject) {
        ServerPlayerEntity player = mock(h, type);
        player.refreshPositionAndAngles(new Vec3d(subject.getX() + 1.5d, subject.getY(), subject.getZ() + 0.5d), 0.0f, 0.0f);
        return player;
    }

    /** Place through the actual item interaction. */
    private static void realPlace(TestContext h, Item item, BlockPos clicked, Direction face) {
        ItemStack stack = new ItemStack(item);
        PlayerEntity player = h.createMockPlayer(GameMode.SURVIVAL);
        player.setStackInHand(Hand.MAIN_HAND, stack);
        Vec3d hit = Vec3d.ofCenter(clicked)
                .add(face.getOffsetX() * 0.5d, face.getOffsetY() * 0.5d, face.getOffsetZ() * 0.5d);
        stack.useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND,
                new BlockHitResult(hit, face, clicked, false)));
    }

    /** Quiet scenery write: no neighbour notification, so nothing in the scene moves on its own. */
    private static void put(ServerWorld w, BlockPos pos, BlockState state) {
        w.setBlockState(pos, state, 2);
    }

    private static void clear(ServerWorld w, BlockPos pos) {
        w.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
    }

    /** Seeds a chosen stored height. The only way to reach a deep or out-of-envelope value on purpose. */
    private static void authorFact(ServerWorld w, BlockPos pos, double dy) {
        SlabAnchorAttachment.writePlacementDyBatch(w, java.util.Map.of(pos, Double.doubleToRawLongBits(dy)));
        SlabAnchorAttachment.markPostPolicyPlacements(w, java.util.List.of(pos));
    }

    private static boolean factPresent(ServerWorld w, BlockPos pos) {
        return SlabAnchorAttachment.rawPlacementDyFact(w, pos).present();
    }

    private static long factBits(ServerWorld w, BlockPos pos) {
        return SlabAnchorAttachment.rawPlacementDyFact(w, pos).rawBits();
    }

    private static double factValue(ServerWorld w, BlockPos pos) {
        return SlabAnchorAttachment.rawPlacementDyFact(w, pos).valueOrNaN();
    }

    private static ManualDyAdjustServer.Result nudge(
            TestContext h, ServerPlayerEntity player, BlockPos pos, int direction
    ) {
        ServerWorld w = h.getWorld();
        return ManualDyAdjustServer.apply(player, pos, direction, Block.getRawIdFromState(w.getBlockState(pos)));
    }

    private static void expect(
            TestContext h, BlockPos pos, ManualDyAdjustServer.Result result,
            ManualDyAdjustServer.Outcome wanted
    ) {
        if (result.outcome() != wanted) {
            throw new AssertionError("expected " + wanted + ", got " + result.outcome());
        }
    }

    private static void expectFact(TestContext h, BlockPos pos, double wanted) {
        ServerWorld w = h.getWorld();
        if (!factPresent(w, pos)) {
            throw new AssertionError("expected a stored height of " + wanted + ", found none");
        }
        double actual = factValue(w, pos);
        if (Math.abs(actual - wanted) > EPS) {
            throw new AssertionError("expected a stored height of " + wanted + ", got " + actual);
        }
    }

    private interface FrozenBody {
        void run();
    }

    /** The two rows that must read through the frozen store run inside this and restore the flag. */
    private static void withFrozen(FrozenBody body) {
        boolean previous = SlabAnchorAttachment.FROZEN_DY_ENABLED;
        SlabAnchorAttachment.FROZEN_DY_ENABLED = true;
        try {
            body.run();
        } finally {
            SlabAnchorAttachment.FROZEN_DY_ENABLED = previous;
        }
    }

    /** A flat player-placed stone at (2,2,2) with ground under it. Returns the placed cell. */
    private static BlockPos placedOnGround(TestContext h, ServerWorld w) {
        BlockPos ground = h.getAbsolutePos(new BlockPos(2, 1, 2));
        put(w, ground, Blocks.STONE.getDefaultState());
        realPlace(h, Items.STONE, ground, Direction.UP);
        return ground.up();
    }

    /** The same, with the ground removed afterwards so the support gate cannot be the refusal. */
    private static BlockPos placedOverAir(TestContext h, ServerWorld w) {
        BlockPos subject = placedOnGround(h, w);
        clear(w, subject.down());
        return subject;
    }

    /** A stone cell whose stored height is authored outright — no placement transaction involved. */
    private static BlockPos seededCell(TestContext h, ServerWorld w, BlockPos relative, double dy) {
        BlockPos pos = h.getAbsolutePos(relative);
        put(w, pos, Blocks.STONE.getDefaultState());
        authorFact(w, pos, dy);
        return pos;
    }

    private static void requireSharedWorldVenue(TestContext h) {
        // Without this the permission rows would be measuring the singleplayer branch, which is
        // permissive for everyone and would make the refusal rows pass for the wrong reason.
        if (ManualDyAdjustServer.effectivelySingleplayer(h.getWorld().getServer())) {
            throw new AssertionError(
                    "premise: this venue must be shared-world shaped or the permission rows measure nothing");
        }
    }

    // ── 1. the premise every other row rests on ─────────────────────────────

    /** Reddened by: making the placement path skip publishing a fact for a zero-height placement. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void flatFullBlockPlacedThroughUseOnCarriesAZeroFact(TestContext h) {
        ServerWorld w = h.getWorld();
        BlockPos subject = placedOnGround(h, w);
        if (!w.getBlockState(subject).isOf(Blocks.STONE)) {
            throw new AssertionError("premise: the use-on placement did not land a stone block");
        }
        expectFact(h, subject, 0.0d);
        h.complete();
    }

    // ── 2-5. the step itself and its two bounds ─────────────────────────────

    /** Reddened by: changing ManualDyEnvelope.STEP, or dropping the writePlacementDy call in apply. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void lowerStepsTheStoredFactByExactlyOneHalf(TestContext h) {
        ServerWorld w = h.getWorld();
        BlockPos subject = placedOverAir(h, w);
        expectFact(h, subject, 0.0d);
        ManualDyAdjustServer.Result result = nudge(h, aimer(h, GameMode.CREATIVE, subject), subject, -1);
        expect(h, subject, result, ManualDyAdjustServer.Outcome.APPLIED);
        if (factBits(w, subject) != Double.doubleToRawLongBits(-0.5d)) {
            throw new AssertionError("a lower nudge must store exactly -0.5, got " + factValue(w, subject));
        }
        h.complete();
    }

    /** Reddened by: inverting the sign the raise key passes into ManualDyEnvelope.step. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void raiseStepsTheStoredFactBackUpBitIdentically(TestContext h) {
        ServerWorld w = h.getWorld();
        BlockPos subject = placedOnGround(h, w);
        authorFact(w, subject, -1.0d);
        ManualDyAdjustServer.Result result = nudge(h, aimer(h, GameMode.CREATIVE, subject), subject, 1);
        expect(h, subject, result, ManualDyAdjustServer.Outcome.APPLIED);
        if (factBits(w, subject) != Double.doubleToRawLongBits(-0.5d)) {
            throw new AssertionError("a raise nudge must store exactly -0.5, got " + factValue(w, subject));
        }
        h.complete();
    }

    /** Reddened by: deepening ManualDyEnvelope.MIN_DY, or reporting APPLIED for a no-op step. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void lowerAtTheEnvelopeFloorClampsAndReportsTheFloor(TestContext h) {
        ServerWorld w = h.getWorld();
        if (!(ManualDyEnvelope.MIN_DY < 0.0d) || !Double.isFinite(ManualDyEnvelope.MIN_DY)) {
            throw new AssertionError("premise: the envelope floor must be a finite negative depth");
        }
        BlockPos subject = seededCell(h, w, new BlockPos(2, 3, 2), ManualDyEnvelope.MIN_DY);
        ManualDyAdjustServer.Result result = nudge(h, aimer(h, GameMode.CREATIVE, subject), subject, -1);
        expect(h, subject, result, ManualDyAdjustServer.Outcome.CLAMPED_FLOOR);
        expectFact(h, subject, ManualDyEnvelope.MIN_DY);
        h.complete();
    }

    /** Reddened by: raising ManualDyEnvelope.MAX_DY above flush, which would re-open positive heights. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void raiseAtTheEnvelopeCeilingClampsAndReportsTheCeiling(TestContext h) {
        ServerWorld w = h.getWorld();
        BlockPos subject = seededCell(h, w, new BlockPos(2, 3, 2), ManualDyEnvelope.MAX_DY);
        ManualDyAdjustServer.Result result = nudge(h, aimer(h, GameMode.CREATIVE, subject), subject, 1);
        expect(h, subject, result, ManualDyAdjustServer.Outcome.CLAMPED_CEILING);
        expectFact(h, subject, ManualDyEnvelope.MAX_DY);
        h.complete();
    }

    // ── 6-7. the two refusals that protect the store ────────────────────────

    /** Reddened by: replacing the out-of-envelope refusal with a clamp into the envelope. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void anOutOfEnvelopeStoredHeightIsRefusedNotSnapped(TestContext h) {
        ServerWorld w = h.getWorld();
        BlockPos subject = seededCell(h, w, new BlockPos(2, 3, 2), 1.0d);
        long before = factBits(w, subject);

        ManualDyAdjustServer.Result raised = nudge(h, aimer(h, GameMode.CREATIVE, subject), subject, 1);
        expect(h, subject, raised, ManualDyAdjustServer.Outcome.DENIED_OUT_OF_ENVELOPE);
        ManualDyAdjustServer.Result lowered = nudge(h, aimer(h, GameMode.CREATIVE, subject), subject, -1);
        expect(h, subject, lowered, ManualDyAdjustServer.Outcome.DENIED_OUT_OF_ENVELOPE);

        if (factBits(w, subject) != before) {
            throw new AssertionError("a refused out-of-envelope height must be left byte-identical, got " + factValue(w, subject));
        }
        h.complete();
    }

    /** Reddened by: minting a fact for a fact-less cell instead of refusing it. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void aCellWithNoRecordedHeightIsRefusedAndMintsNothing(TestContext h) {
        ServerWorld w = h.getWorld();
        BlockPos subject = h.getAbsolutePos(new BlockPos(2, 3, 2));
        put(w, subject, Blocks.STONE.getDefaultState());
        if (factPresent(w, subject)) {
            throw new AssertionError("premise: scenery placed with setBlock must carry no fact");
        }
        ManualDyAdjustServer.Result result = nudge(h, aimer(h, GameMode.CREATIVE, subject), subject, -1);
        expect(h, subject, result, ManualDyAdjustServer.Outcome.DENIED_NO_FACT);
        if (factPresent(w, subject)) {
            throw new AssertionError("a refused fact-less cell must still carry no fact");
        }
        h.complete();
    }

    // ── 8-9. the support gate ───────────────────────────────────────────────

    /** Reddened by: deleting the supported() check, which would let a block sink into the ground. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void loweringIntoTheSurfaceBelowIsRefused(TestContext h) {
        ServerWorld w = h.getWorld();
        BlockPos subject = placedOnGround(h, w);
        expectFact(h, subject, 0.0d);
        ManualDyAdjustServer.Result result = nudge(h, aimer(h, GameMode.CREATIVE, subject), subject, -1);
        expect(h, subject, result, ManualDyAdjustServer.Outcome.DENIED_NO_SUPPORT);
        expectFact(h, subject, 0.0d);
        h.complete();
    }

    /** Reddened by: reading the support's grid top instead of its visible (stored) top. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void loweringOntoALoweredSupportIsAllowedDownToItsRealTop(TestContext h) {
        ServerWorld w = h.getWorld();
        BlockPos support = seededCell(h, w, new BlockPos(2, 2, 2), -0.5d);
        BlockPos subject = seededCell(h, w, new BlockPos(2, 3, 2), 0.0d);

        ManualDyAdjustServer.Result onto = nudge(h, aimer(h, GameMode.CREATIVE, subject), subject, -1);
        expect(h, subject, onto, ManualDyAdjustServer.Outcome.APPLIED);
        expectFact(h, subject, -0.5d);

        ManualDyAdjustServer.Result past = nudge(h, aimer(h, GameMode.CREATIVE, subject), subject, -1);
        expect(h, subject, past, ManualDyAdjustServer.Outcome.DENIED_NO_SUPPORT);
        expectFact(h, subject, -0.5d);
        expectFact(h, support, -0.5d);
        h.complete();
    }

    // ── 10-11. what the request must prove about itself ─────────────────────

    /** Reddened by: dropping the palette-state-id comparison from apply(). */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void aStaleTargetStateIsRefused(TestContext h) {
        ServerWorld w = h.getWorld();
        BlockPos subject = placedOverAir(h, w);
        int wrongId = Block.getRawIdFromState(Blocks.DIRT.getDefaultState());
        if (wrongId == Block.getRawIdFromState(w.getBlockState(subject))) {
            throw new AssertionError("premise: the control state id must differ from the subject's");
        }
        ManualDyAdjustServer.Result stale = ManualDyAdjustServer.apply(
                aimer(h, GameMode.CREATIVE, subject), subject, -1, wrongId);
        expect(h, subject, stale, ManualDyAdjustServer.Outcome.DENIED_STALE_TARGET);
        expectFact(h, subject, 0.0d);

        ManualDyAdjustServer.Result matching = nudge(h, aimer(h, GameMode.CREATIVE, subject), subject, -1);
        if (matching.outcome() == ManualDyAdjustServer.Outcome.DENIED_STALE_TARGET) {
            throw new AssertionError("the matching state id must not be refused as stale");
        }
        h.complete();
    }

    /** Reddened by: dropping the interaction-range check, or widening its padding past vanilla's. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void anOutOfReachCellIsRefused(TestContext h) {
        ServerWorld w = h.getWorld();
        BlockPos subject = seededCell(h, w, new BlockPos(6, 6, 6), 0.0d);

        ServerPlayerEntity far = mock(h, GameMode.CREATIVE);
        BlockPos corner = h.getAbsolutePos(new BlockPos(0, 1, 0));
        far.refreshPositionAndAngles(new Vec3d(corner.getX() + 0.5d, corner.getY(), corner.getZ() + 0.5d), 0.0f, 0.0f);
        expect(h, subject, nudge(h, far, subject, -1), ManualDyAdjustServer.Outcome.DENIED_RANGE);
        expectFact(h, subject, 0.0d);

        ManualDyAdjustServer.Result near = nudge(h, aimer(h, GameMode.CREATIVE, subject), subject, -1);
        if (near.outcome() == ManualDyAdjustServer.Outcome.DENIED_RANGE) {
            throw new AssertionError("a mock standing beside the subject must be within reach");
        }
        h.complete();
    }

    // ── 12-14. the permission ruling (maintainer ruling, 2026-09-06) ────────

    /** Reddened by: dropping the permission gate, or making multiplayerPermitted return true. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void multiplayerSurvivalNonOpIsRefused(TestContext h) {
        requireSharedWorldVenue(h);
        ServerWorld w = h.getWorld();
        BlockPos subject = seededCell(h, w, new BlockPos(2, 3, 2), 0.0d);
        ServerPlayerEntity player = aimer(h, GameMode.SURVIVAL, subject);
        if (ManualDyAdjustServer.multiplayerPermitted(player)) {
            throw new AssertionError("premise: a survival non-op mock must not be permitted");
        }
        expect(h, subject, nudge(h, player, subject, -1), ManualDyAdjustServer.Outcome.DENIED_PERMISSION);
        expectFact(h, subject, 0.0d);
        h.complete();
    }

    /** Reddened by: removing the creative disjunct from multiplayerPermitted. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void multiplayerCreativePlayerIsPermitted(TestContext h) {
        requireSharedWorldVenue(h);
        ServerWorld w = h.getWorld();
        BlockPos subject = seededCell(h, w, new BlockPos(2, 3, 2), 0.0d);
        ServerPlayerEntity player = aimer(h, GameMode.CREATIVE, subject);
        if (!ManualDyAdjustServer.multiplayerPermitted(player)) {
            throw new AssertionError("a creative player must be permitted on a shared world");
        }
        expect(h, subject, nudge(h, player, subject, -1), ManualDyAdjustServer.Outcome.APPLIED);
        expectFact(h, subject, -0.5d);
        h.complete();
    }

    /**
     * Reddened by: removing the permission-level disjunct, or moving the threshold off gamemaster in
     * either direction. The op level is pinned EXPLICITLY on both sides of the threshold: the
     * gametest server's default operator grant is level 0, so a bare {@code op(nameAndId)} here mints
     * an operator with no power and proves nothing about the ruling's "level 2 or higher".
     */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void multiplayerOppedSurvivalPlayerIsPermitted(TestContext h) {
        requireSharedWorldVenue(h);
        ServerWorld w = h.getWorld();
        BlockPos subject = seededCell(h, w, new BlockPos(2, 3, 2), 0.0d);
        ServerPlayerEntity player = aimer(h, GameMode.SURVIVAL, subject);
        if (ManualDyAdjustServer.multiplayerPermitted(player)) {
            throw new AssertionError("premise: the mock must start un-opped");
        }
        PlayerManager list = w.getServer().getPlayerManager();
        try {
            // Control: one level BELOW the threshold is still refused, and a refused request records
            // no rate-limit tick, so the same mock can be re-tried below.
            list.getOpList().add(new OperatorEntry(player.getGameProfile(), 1, false));
            if (ManualDyAdjustServer.multiplayerPermitted(player)) {
                throw new AssertionError("a level-1 operator in survival must not be permitted");
            }
            expect(h, subject, nudge(h, player, subject, -1), ManualDyAdjustServer.Outcome.DENIED_PERMISSION);
            expectFact(h, subject, 0.0d);

            list.getOpList().remove(player.getGameProfile());
            list.getOpList().add(new OperatorEntry(player.getGameProfile(), 2, false));
            if (!ManualDyAdjustServer.multiplayerPermitted(player)) {
                throw new AssertionError("a level-2 operator in survival must be permitted");
            }
            expect(h, subject, nudge(h, player, subject, -1), ManualDyAdjustServer.Outcome.APPLIED);
            expectFact(h, subject, -0.5d);
        } finally {
            list.getOpList().remove(player.getGameProfile());
        }
        h.complete();
    }

    // ── 15-16. what a nudge is allowed to touch ─────────────────────────────

    /** Reddened by: widening the write in apply() from one cell to a neighbourhood. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void aNudgeMovesNoNeighbourFact(TestContext h) {
        ServerWorld w = h.getWorld();
        BlockPos subject = seededCell(h, w, new BlockPos(2, 3, 2), 0.0d);
        BlockPos east = seededCell(h, w, new BlockPos(3, 3, 2), -1.0d);
        BlockPos north = seededCell(h, w, new BlockPos(2, 3, 1), -1.5d);
        BlockPos above = seededCell(h, w, new BlockPos(2, 4, 2), -1.0d);
        long eastBefore = factBits(w, east);
        long northBefore = factBits(w, north);
        long aboveBefore = factBits(w, above);

        expect(h, subject, nudge(h, aimer(h, GameMode.CREATIVE, subject), subject, -1),
                ManualDyAdjustServer.Outcome.APPLIED);
        expectFact(h, subject, -0.5d);

        if (factBits(w, east) != eastBefore || factBits(w, north) != northBefore
                || factBits(w, above) != aboveBefore) {
            throw new AssertionError("a nudge must move no neighbour's stored height");
        }
        if (factPresent(w, subject.down())) {
            throw new AssertionError("a nudge must not mint a fact under the subject");
        }
        h.complete();
    }

    /**
     * Reddened by: deleting the ConnectorPlacementSettle call from apply(). Runs frozen-ON because the
     * connector rule reads the drawn height, and the drawn height only follows the store with the
     * frozen read enabled.
     */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void connectorArmsAreSettledAfterANudge(TestContext h) {
        withFrozen(() -> {
            ServerWorld w = h.getWorld();
            BlockPos a = h.getAbsolutePos(new BlockPos(2, 3, 2));
            BlockPos b = a.east();
            put(w, b.down(), Blocks.STONE.getDefaultState());
            put(w, a, Blocks.OAK_FENCE.getDefaultState());
            put(w, b, Blocks.OAK_FENCE.getDefaultState());
            authorFact(w, a, 0.0d);
            authorFact(w, b, 0.0d);
            // Bring both ends to the fixed point of vanilla's own arm derivation, so the scene starts
            // joined and only the nudge can break it.
            for (BlockPos cell : new BlockPos[]{a, b, a}) {
                put(w, cell, Block.postProcessState(w.getBlockState(cell), w, cell));
            }
            if (!w.getBlockState(a).get(HorizontalConnectingBlock.EAST)
                    || !w.getBlockState(b).get(HorizontalConnectingBlock.WEST)) {
                throw new AssertionError("premise: a level fence pair must start joined");
            }

            expect(h, a, nudge(h, aimer(h, GameMode.CREATIVE, a), a, -1),
                    ManualDyAdjustServer.Outcome.APPLIED);

            if (w.getBlockState(a).get(HorizontalConnectingBlock.EAST)) {
                throw new AssertionError("the nudged fence must drop its arm across the new step");
            }
            if (w.getBlockState(b).get(HorizontalConnectingBlock.WEST)) {
                throw new AssertionError("the untouched neighbour's arm must be settled too");
            }
        });
        h.complete();
    }

    // ── 17-18. the reply, and the rate limit ────────────────────────────────

    /** Reddened by: editing any of the four asserted strings, or the applied line splice. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void theFeedbackStringsAreTheOnesSpecified(TestContext h) {
        ServerWorld w = h.getWorld();
        BlockPos subject = seededCell(h, w, new BlockPos(2, 3, 2), -1.0d);
        ServerPlayerEntity player = aimer(h, GameMode.CREATIVE, subject);

        withFrozen(() -> {
            String applied = ManualDyAdjustServer.describe(player, subject,
                    new ManualDyAdjustServer.Result(ManualDyAdjustServer.Outcome.APPLIED, -0.5d, -1.0d));
            if (!applied.startsWith("[slabdy] target=")) {
                throw new AssertionError("the applied reply must be the shipped row's head: " + applied);
            }
            if (!applied.contains("dy=-1.000")) {
                throw new AssertionError("the applied reply must carry the new height: " + applied);
            }
        });

        assertReply(h, player, subject, ManualDyAdjustServer.Outcome.CLAMPED_FLOOR,
                "[slabbed] already at the lowest height");
        assertReply(h, player, subject, ManualDyAdjustServer.Outcome.DENIED_PERMISSION,
                "[slabbed] adjusting heights here needs creative mode or op level 2");
        assertReply(h, player, subject, ManualDyAdjustServer.Outcome.DENIED_NO_FACT,
                "[slabbed] that block has no recorded height; break and place it to adjust it");
        h.complete();
    }

    private static void assertReply(
            TestContext h, ServerPlayerEntity player, BlockPos pos,
            ManualDyAdjustServer.Outcome outcome, String wanted
    ) {
        String actual = ManualDyAdjustServer.describe(
                player, pos, new ManualDyAdjustServer.Result(outcome, Double.NaN, Double.NaN));
        if (!wanted.equals(actual)) {
            throw new AssertionError("reply for " + outcome + " must be \"" + wanted + "\", got \"" + actual + "\"");
        }
    }

    /** Reddened by: deleting the per-player tick guard, or keying it on something other than identity. */
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void aSecondNudgeInTheSameTickIsRefused(TestContext h) {
        ServerWorld w = h.getWorld();
        BlockPos first = seededCell(h, w, new BlockPos(2, 3, 2), 0.0d);
        BlockPos second = seededCell(h, w, new BlockPos(4, 3, 2), 0.0d);
        ServerPlayerEntity player = aimer(h, GameMode.CREATIVE, first);

        expect(h, first, nudge(h, player, first, -1), ManualDyAdjustServer.Outcome.APPLIED);
        expectFact(h, first, -0.5d);

        player.refreshPositionAndAngles(new Vec3d(second.getX() + 1.5d, second.getY(), second.getZ() + 0.5d), 0.0f, 0.0f);
        expect(h, second, nudge(h, player, second, -1), ManualDyAdjustServer.Outcome.DENIED_RATE);
        expectFact(h, second, 0.0d);

        // A different player is not rate-limited by the first player's adjust.
        expect(h, second, nudge(h, aimer(h, GameMode.CREATIVE, second), second, -1),
                ManualDyAdjustServer.Outcome.APPLIED);
        h.complete();
    }
}
