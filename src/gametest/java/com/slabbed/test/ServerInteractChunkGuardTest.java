package com.slabbed.test;

import com.mojang.authlib.GameProfile;
import com.slabbed.gametest.ServerInteractChunkGuardProbe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.common.ForgeMod;

/** The real packet handler must admit distance and chunk readiness before reading the target. */
@GameTestHolder("slabbed")
@PrefixGameTestTemplate(false)
public final class ServerInteractChunkGuardTest {
    @GameTest(template = "empty")
    public void distantUnloadedPacketNeverReadsTarget(GameTestHelper ctx) {
        checkRejected(ctx, true, false);
    }

    @GameTest(template = "empty")
    public void nearbyUnloadedPacketNeverReadsTarget(GameTestHelper ctx) {
        checkRejected(ctx, false, false);
    }

    @GameTest(template = "empty")
    public void distantLoadedPacketNeverReadsTarget(GameTestHelper ctx) {
        checkRejected(ctx, true, true);
    }

    @GameTest(template = "empty")
    public void nearbyLoadedPacketStillPlacesBlock(GameTestHelper ctx) {
        ServerLevel world = ctx.getLevel();
        BlockPos target = ctx.absolutePos(new BlockPos(2, 2, 2)).immutable();
        world.setBlock(target, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        world.setBlock(target.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        ServerPlayer player = player(world, target, false);
        ServerInteractChunkGuardProbe.begin(world, target, false);
        try {
            send(player, target);
            ctx.assertTrue(ServerInteractChunkGuardProbe.reads > 0,
                    "positive control must reach the target through the real packet handler");
        } finally {
            ServerInteractChunkGuardProbe.end();
        }
        ctx.assertTrue(world.getBlockState(target.above()).is(Blocks.STONE),
                "an admitted nearby packet must still place its block");
        ctx.succeed();
    }

    @GameTest(template = "empty")
    public void extendedReachLoadedPacketStillPlacesBlock(GameTestHelper ctx) {
        ServerLevel world = ctx.getLevel();
        BlockPos target = ctx.absolutePos(new BlockPos(2, 2, 2)).immutable();
        world.setBlock(target, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        world.setBlock(target.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        ServerPlayer player = player(world, target, false);
        player.getAttribute(ForgeMod.BLOCK_REACH.get()).setBaseValue(24.0d);
        player.setPos(target.getX() + 12.5d, target.getY() + 1.0d, target.getZ() + 0.5d);
        ServerInteractChunkGuardProbe.begin(world, target, false);
        try {
            send(player, target);
            ctx.assertTrue(ServerInteractChunkGuardProbe.reads > 0,
                    "an admitted extended-reach packet must reach its selected target");
        } finally {
            ServerInteractChunkGuardProbe.end();
        }
        ctx.assertTrue(world.getBlockState(target.above()).is(Blocks.STONE),
                "the early guard must preserve Forge's extended block-reach attribute");
        ctx.succeed();
    }

    private static void checkRejected(GameTestHelper ctx, boolean distant, boolean loaded) {
        ServerLevel world = ctx.getLevel();
        BlockPos local = ctx.absolutePos(new BlockPos(2, 2, 2)).immutable();
        BlockPos target = loaded ? local : local.offset(1 << 18, 0, 1 << 18);
        ctx.assertTrue(world.hasChunkAt(target) == loaded,
                "premise: the selected chunk must have the requested readiness");
        ServerPlayer player = player(world, target, distant);
        ServerInteractChunkGuardProbe.begin(world, target, true);
        try {
            try {
                send(player, target);
            } catch (ServerInteractChunkGuardProbe.ReadAttempt expected) {
                // The trap prevents the vulnerable path from generating a real absent chunk.
            }
            ctx.assertTrue(ServerInteractChunkGuardProbe.reads == 0,
                    "rejected packet read its selected cell before admission");
        } finally {
            ServerInteractChunkGuardProbe.end();
        }
        ctx.assertTrue(world.hasChunkAt(target) == loaded,
                "rejected packet must not change chunk readiness");
        ctx.succeed();
    }

    private static ServerPlayer player(ServerLevel world, BlockPos target, boolean distant) {
        ServerPlayer player = new ServerPlayer(world.getServer(), world,
                new GameProfile(UUID.randomUUID(), "tester"));
        new ServerGamePacketListenerImpl(world.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        player.setPos(target.getX() + (distant ? 128.5d : 0.5d),
                target.getY() + 1.0d, target.getZ() + 0.5d);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE, 2));
        return player;
    }

    private static void send(ServerPlayer player, BlockPos target) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(target).add(0.0d, 0.5d, 0.0d),
                Direction.UP, target, false);
        player.connection.handleUseItemOn(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, hit, 0));
    }
}
