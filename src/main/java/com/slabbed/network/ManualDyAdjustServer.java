package com.slabbed.network;

import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.anchor.SlabPlacementDyAttachment;
import com.slabbed.util.SlabbedPermissions;
import com.slabbed.placement.LandingResolver;
import com.slabbed.util.ManualDyEnvelope;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.text.Text;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server side of the manual height nudge: the player aims at a block they placed and steps its
 * stored height by one half-step.
 *
 * <p><b>LAW.md.</b> This writes ONE cell — the cell the player is aiming at — and no other. It is not
 * a neighbour update, and no read anywhere re-derives a height because of it: the value goes into the
 * same store placement writes to, and every later read returns it verbatim. A deliberate player act ON
 * a block is the same category as the original placement, not the neighbour edit LAW 1 prohibits
 * (maintainer ruling, 2026-09-06).
 *
 * <p><b>Permission.</b> In singleplayer everyone may nudge; on a shared world it takes creative mode
 * or permission level 2 (maintainer ruling, 2026-09-06).
 *
 * <p><b>Envelope.</b> {@link ManualDyEnvelope}. A stored value already OUTSIDE the envelope is refused
 * rather than snapped: clamping one would invert the key's direction, and snapping would rewrite a
 * historical defect by an amount the player did not ask for. Break and re-place such a block instead.
 *
 * <p><b>Support.</b> A nudge may not sink the block's visible bottom plane below the visible top plane
 * of the first non-air cell beneath it. That is the same seat placement itself computes, so this tool
 * can never author a depth the placement path would not have produced — which matters because
 * collision is compensated only for movement, and clips would keep seeing the unlowered box.
 *
 * <p><b>Split.</b> {@link #apply} is a pure decision that returns a {@link Result} and sends nothing;
 * {@code notify} is a separate step. A headless mock server player has no connection, so any path that
 * sent a message would be untestable — the decisions are the part worth testing.
 */
public final class ManualDyAdjustServer {

    /** Vanilla pads its own block-interaction range checks by exactly this at both call sites. */
    private static final double BLOCK_RANGE_PADDING = 1.0d;

    /** At least {@code |MIN_DY| + 1} cells, so the search cannot miss the surface a nudge could reach. */
    private static final int SUPPORT_SEARCH_DEPTH = 4;

    private static final double EPS = 1.0e-9d;

    /** One adjust per player per tick. Pruned to the current tick on every adjust, so it stays bounded. */
    private static final Map<UUID, Long> LAST_ADJUST_TICK = new HashMap<>();

    private ManualDyAdjustServer() {
    }

    public enum Outcome {
        APPLIED,
        CLAMPED_FLOOR,
        CLAMPED_CEILING,
        DENIED_PERMISSION,
        DENIED_RANGE,
        DENIED_UNLOADED,
        DENIED_AIR,
        DENIED_STALE_TARGET,
        DENIED_NO_FACT,
        DENIED_OUT_OF_ENVELOPE,
        DENIED_NO_SUPPORT,
        DENIED_RATE,
        DENIED_STORE
    }

    /** {@code oldDy}/{@code newDy} are NaN where no stored value was in play. */
    public record Result(Outcome outcome, double oldDy, double newDy) {
        static Result denied(Outcome outcome) {
            return new Result(outcome, Double.NaN, Double.NaN);
        }
    }

    // ---- the permission ruling, as typed predicates ----
    // Deliberately NOT one function of three same-typed booleans: that shape makes the call site's
    // argument order untestable, because swapping two arguments reddens nothing. With typed
    // parameters there is nothing left to swap.

    /**
     * A world is "effectively singleplayer" only while nobody else can join it. An integrated server
     * keeps its singleplayer profile after Open-to-LAN, so {@code isSingleplayer()} alone would hand
     * the tool to every guest.
     */
    public static boolean effectivelySingleplayer(MinecraftServer server) {
        return server != null && server.isSingleplayer() && !server.isRemote();
    }

    /** Shared-world half of the ruling: creative mode OR permission level 2 or higher. */
    public static boolean multiplayerPermitted(ServerPlayerEntity player) {
        return player != null
                && (player.isCreative()
                || SlabbedPermissions.isGamemaster(player.getCommandSource()));
    }

    public static boolean permitted(MinecraftServer server, ServerPlayerEntity player) {
        return effectivelySingleplayer(server) || multiplayerPermitted(player);
    }

    // ---- the transaction ----

    public static void registerReceiver() {
        // Fabric dispatches this on the server main thread: the networking module routes a custom
        // payload through MinecraftServer.packetProcessor().scheduleIfPossible(listener, packet)
        // before the handler runs — the same contract PlacementDyCorrectionServer already relies on
        // when it mutates its own static map from a receiver.
        ServerPlayNetworking.registerGlobalReceiver(ManualDyAdjustPayload.TYPE, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            if (player == null) {
                return;
            }
            BlockPos pos = BlockPos.fromLong(payload.pos());
            Result result = apply(player, pos, payload.direction(), payload.stateId());
            notify(player, pos, result);
        });
    }

    public static void clearPlayer(ServerPlayerEntity player) {
        if (player != null) {
            LAST_ADJUST_TICK.remove(player.getUuid());
        }
    }

    /**
     * Validates and applies the nudge. Returns what happened and sends NOTHING — the notification is a
     * separate step so a gametest can drive this with a mock player that has no connection.
     */
    public static Result apply(ServerPlayerEntity player, BlockPos pos, int direction, int expectedStateId) {
        if (player == null || pos == null || (direction != 1 && direction != -1)) {
            return Result.denied(Outcome.DENIED_PERMISSION);
        }
        ServerWorld level = player.getEntityWorld();
        if (!permitted(level.getServer(), player)) {
            return Result.denied(Outcome.DENIED_PERMISSION);
        }
        if (!player.canInteractWithBlockAt(pos, BLOCK_RANGE_PADDING)) {
            return Result.denied(Outcome.DENIED_RANGE);
        }
        if (!level.isChunkLoaded(net.minecraft.util.math.ChunkPos.toLong(pos))) {
            return Result.denied(Outcome.DENIED_UNLOADED);
        }
        if (!level.canEntityModifyAt(player, pos)) return Result.denied(Outcome.DENIED_PERMISSION);
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return Result.denied(Outcome.DENIED_AIR);
        }
        // The cell must still hold the block the player was aiming at. Without this, a break-and-
        // replace racing the packet lands the nudge on a stranger while the stale fact still reads
        // present().
        if (Block.getRawIdFromState(state) != expectedStateId) {
            return Result.denied(Outcome.DENIED_STALE_TARGET);
        }

        // Only a cell that ALREADY carries a recorded placement height may be nudged; a fact-less cell
        // is refused and mints nothing. A stored fact exists only for a cell that ran a placement
        // transaction, and the frozen read lane depends on that premise — minting one here would open
        // the compat world-hole guard by hand.
        SlabPlacementDyAttachment.PlacementDyFact fact = SlabPlacementDyAttachment.rawFact(level, pos);
        if (!fact.present()) {
            return Result.denied(Outcome.DENIED_NO_FACT);
        }
        double current = fact.valueOrNaN();
        if (!ManualDyEnvelope.inEnvelope(current)) {
            // Refused, never snapped — see the class javadoc.
            return new Result(Outcome.DENIED_OUT_OF_ENVELOPE, current, current);
        }

        double next = ManualDyEnvelope.step(current, direction);
        if (next == current) {
            return new Result(direction < 0 ? Outcome.CLAMPED_FLOOR : Outcome.CLAMPED_CEILING, current, current);
        }
        if (next < current && !supported(level, pos, state, next)) {
            return new Result(Outcome.DENIED_NO_SUPPORT, current, current);
        }

        long tick = level.getServer().getTicks();
        LAST_ADJUST_TICK.entrySet().removeIf(entry -> entry.getValue() == null || entry.getValue() != tick);
        if (LAST_ADJUST_TICK.putIfAbsent(player.getUuid(), tick) != null) {
            return Result.denied(Outcome.DENIED_RATE);
        }

        if (!SlabPlacementDyAttachment.writeBatch(level, Map.of(pos, Double.doubleToRawLongBits(next)))) {
            return Result.denied(Outcome.DENIED_STORE);
        }
        settleConnector(level, pos);
        for (Direction directionOnPlane : Direction.Type.HORIZONTAL) {
            settleConnector(level, pos.offset(directionOnPlane));
        }
        return new Result(Outcome.APPLIED, current, next);
    }

    private static void settleConnector(ServerWorld world, BlockPos pos) {
        BlockState before = world.getBlockState(pos);
        if (!SlabAnchorAttachment.isConnectingStructural(before)) return;
        BlockState after = Block.postProcessState(before, world, pos);
        if (after != before && after.isOf(before.getBlock())) {
            world.setBlockState(pos, after, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
        }
    }

    /**
     * True when a block drawn at {@code candidateDy} still rests on (or above) the first real surface
     * beneath it. Uses the placement-time authority, so this tool can never author a depth placement
     * itself would refuse.
     */
    static boolean supported(ServerWorld level, BlockPos pos, BlockState state, double candidateDy) {
        double bottom = pos.getY() + candidateDy + LandingResolver.bottomPlaneOffset(state);
        for (int depth = 1; depth <= SUPPORT_SEARCH_DEPTH; depth++) {
            BlockPos below = pos.down(depth);
            BlockState belowState = level.getBlockState(below);
            if (belowState.isAir()) {
                continue;
            }
            double top = below.getY()
                    + LandingResolver.visibleOwnerDy(level, below, belowState)
                    + LandingResolver.topPlaneOffset(belowState);
            return bottom >= top - EPS;
        }
        return true;   // nothing beneath within reach: only the envelope constrains it
    }

    private static void notify(ServerPlayerEntity player, BlockPos pos, Result result) {
        // OVERLAY (action bar), not chat. acceptsSystemMessages returns the overlay flag when a
        // player's chat visibility is HIDDEN, so this is the only channel that reaches such a player —
        // and a transient per-keypress result belongs on the action bar anyway.
        player.sendMessage(Text.literal(describe(player, pos, result)), true);
    }

    /** Public so a headless row can assert the exact strings without a player connection. */
    public static String describe(ServerPlayerEntity player, BlockPos pos, Result result) {
        return switch (result.outcome()) {
            case APPLIED -> String.format(java.util.Locale.ROOT, "[slabdy] target=%s dy=%.3f",
                    net.minecraft.registry.Registries.BLOCK.getId(player.getEntityWorld().getBlockState(pos).getBlock()),
                    result.newDy());
            case CLAMPED_FLOOR -> "[slabbed] already at the lowest height";
            case CLAMPED_CEILING -> "[slabbed] already at full height";
            case DENIED_PERMISSION -> "[slabbed] adjusting heights here needs creative mode or op level 2";
            case DENIED_RANGE -> "[slabbed] that block is out of reach";
            case DENIED_UNLOADED -> "[slabbed] that block is not loaded";
            case DENIED_AIR -> "[slabbed] there is no block there";
            case DENIED_STALE_TARGET -> "[slabbed] that block changed; aim again";
            case DENIED_NO_FACT -> "[slabbed] that block has no recorded height; break and place it to adjust it";
            case DENIED_OUT_OF_ENVELOPE -> "[slabbed] that block's height is outside the adjustable range";
            case DENIED_NO_SUPPORT -> "[slabbed] there is no room to lower it further";
            case DENIED_RATE -> "[slabbed] slow down";
            case DENIED_STORE -> "[slabbed] the adjusted height could not be stored";
        };
    }
}
