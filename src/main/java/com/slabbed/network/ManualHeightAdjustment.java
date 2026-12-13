package com.slabbed.network;

import com.slabbed.Slabbed;
import com.slabbed.anchor.SlabPlacementHeightAttachment;
import com.slabbed.placement.ConnectorPlacementSettle;
import com.slabbed.util.SlabSupport;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Handles an explicit, single half-step requested by a player. */
public record ManualHeightAdjustment(BlockPos pos, byte direction, int stateId) implements CustomPacketPayload {
    public static final Type<ManualHeightAdjustment> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Slabbed.MOD_ID, "manual_height"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ManualHeightAdjustment> CODEC =
            StreamCodec.of((buffer, payload) -> payload.write(buffer), ManualHeightAdjustment::read);

    @Override
    public Type<ManualHeightAdjustment> type() {
        return TYPE;
    }

    private static final Map<UUID, Integer> LAST_ADJUST_TICK = new HashMap<>();

    public enum Result {
        APPLIED, PERMISSION, RANGE, STALE, NO_HEIGHT, LIMIT, SUPPORT, RATE
    }

    public static ManualHeightAdjustment read(FriendlyByteBuf buffer) {
        return new ManualHeightAdjustment(buffer.readBlockPos(), buffer.readByte(), buffer.readVarInt());
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeBlockPos(pos);
        buffer.writeByte(direction);
        buffer.writeVarInt(stateId);
    }

    void reply(ServerPlayer player) {
        Result result = apply(player);
        if (result != Result.RATE) {
            player.displayClientMessage(Component.translatable("slabbed.nudge." + result.name().toLowerCase(java.util.Locale.ROOT)), true);
        }
    }

    public Result apply(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        boolean singleplayer = server != null && server.isSingleplayer() && !server.isPublished();
        if (player.isSpectator() || !(singleplayer || player.isCreative() || player.hasPermissions(2))) {
            return Result.PERMISSION;
        }
        if (direction != 1 && direction != -1) {
            return Result.LIMIT;
        }
        ServerLevel level = player.serverLevel();
        if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.mayInteract(player, pos) || !player.canInteractWithBlock(pos, 1.0d)) {
            return Result.RANGE;
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) {
            return Result.RANGE;
        }
        BlockState state = chunk.getBlockState(pos);
        if (state.isAir() || Block.getId(state) != stateId) {
            return Result.STALE;
        }
        var stored = SlabPlacementHeightAttachment.storedHalfSteps(chunk, pos);
        if (stored.isEmpty() || SlabSupport.isDynamicCeilingFollower(level, pos, state)) {
            return Result.NO_HEIGHT;
        }
        int tick = server.getTickCount();
        LAST_ADJUST_TICK.values().removeIf(value -> value != tick);
        if (LAST_ADJUST_TICK.putIfAbsent(player.getUUID(), tick) != null) {
            return Result.RATE;
        }
        int next = stored.getAsInt() + direction;
        double minimum = SlabSupport.minResolvedDy();
        if (next > 0 || next * 0.5d < minimum || stored.getAsInt() * 0.5d < minimum) {
            return Result.LIMIT;
        }
        if (direction < 0 && wouldEnterSupport(level, state, next)) {
            return Result.SUPPORT;
        }
        if (!SlabPlacementHeightAttachment.putHalfSteps(chunk, pos, next)) {
            return Result.NO_HEIGHT;
        }
        ConnectorPlacementSettle.afterHeightPublished(level, pos);
        return Result.APPLIED;
    }

    private boolean wouldEnterSupport(ServerLevel level, BlockState placed, int next) {
        var shape = placed.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        double bottom = shape.isEmpty() ? 0.0d : shape.min(Direction.Axis.Y);
        double newBottom = pos.getY() + bottom + next * 0.5d;
        for (int distance = 1; distance <= 4; distance++) {
            BlockPos below = pos.below(distance);
            if (level.isOutsideBuildHeight(below)) {
                break;
            }
            if (!level.getBlockState(below).isAir()) {
                double seat = SlabSupport.getSupportTopFaceYOffset(level, below);
                return !Double.isFinite(seat) || newBottom < below.getY() + 1.0d + seat - 1.0e-9d;
            }
        }
        return true;
    }
}
