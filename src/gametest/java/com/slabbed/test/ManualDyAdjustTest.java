package com.slabbed.test;

import com.mojang.authlib.GameProfile;
import com.slabbed.anchor.SlabPlacementDyAttachment;
import com.slabbed.network.ManualDyAdjustServer;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

public final class ManualDyAdjustTest {
    @GameTest(structure = "fabric-gametest-api-v1:empty")
    public void onlyTheAimedStoredBlockMoves(TestContext test) {
        var world = test.getWorld();
        BlockPos target = test.getAbsolutePos(new BlockPos(3, 4, 3));
        BlockPos adjacent = target.east();
        world.setBlockState(target, Blocks.STONE.getDefaultState());
        world.setBlockState(adjacent, Blocks.STONE.getDefaultState());
        SlabPlacementDyAttachment.record(world, target, -0.5);
        SlabPlacementDyAttachment.record(world, adjacent, -0.5);

        var player = player(test, target, true);
        int stateId = Block.getRawIdFromState(world.getBlockState(target));
        var result = ManualDyAdjustServer.apply(player, target, 1, stateId);
        test.assertTrue(result.outcome() == ManualDyAdjustServer.Outcome.APPLIED
                && SlabPlacementDyAttachment.storedDy(world, target) == 0.0
                && SlabPlacementDyAttachment.storedDy(world, adjacent) == -0.5,
                Text.literal("Raise must move one half step at the aimed block only"));
        result = ManualDyAdjustServer.apply(player, adjacent, 1, stateId);
        test.assertTrue(result.outcome() == ManualDyAdjustServer.Outcome.DENIED_RATE,
                Text.literal("A second adjust in the same tick must leave the other stored block alone"));
        test.complete();
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty")
    public void refusesUnownedUnsafeAndStaleRequests(TestContext test) {
        var world = test.getWorld();
        BlockPos target = test.getAbsolutePos(new BlockPos(3, 4, 3));
        world.setBlockState(target.down(), Blocks.STONE_SLAB.getDefaultState());
        world.setBlockState(target, Blocks.STONE.getDefaultState());
        int id = Block.getRawIdFromState(world.getBlockState(target));
        var builder = player(test, target, true);
        test.assertTrue(ManualDyAdjustServer.apply(builder, target, -1, id).outcome()
                == ManualDyAdjustServer.Outcome.DENIED_NO_FACT, Text.literal("Natural blocks have no height to edit"));
        SlabPlacementDyAttachment.record(world, target, -0.5);
        test.assertTrue(ManualDyAdjustServer.apply(player(test, target, false), target, 1, id).outcome()
                == ManualDyAdjustServer.Outcome.DENIED_PERMISSION, Text.literal("Survival guests cannot change stored heights"));
        test.assertTrue(ManualDyAdjustServer.apply(builder, target, 1, -1).outcome()
                == ManualDyAdjustServer.Outcome.DENIED_STALE_TARGET, Text.literal("A changed block cannot inherit a stale request"));
        test.assertTrue(ManualDyAdjustServer.apply(builder, target, -1, id).outcome()
                == ManualDyAdjustServer.Outcome.DENIED_NO_SUPPORT, Text.literal("Lower cannot sink a block through its support"));
        test.assertTrue(SlabPlacementDyAttachment.storedDy(world, target) == -0.5,
                Text.literal("Rejected requests must preserve the stored position"));
        test.complete();
    }

    private static ServerPlayerEntity player(TestContext test, BlockPos target, boolean creative) {
        var world = test.getWorld();
        var player = new ServerPlayerEntity(world.getServer(), world,
                new GameProfile(UUID.randomUUID(), "SlabbedProof"), SyncedClientOptions.createDefault()) {
            @Override
            public boolean isCreative() {
                return creative;
            }
        };
        player.setPosition(target.getX() + 0.5, target.getY(), target.getZ() - 1.5);
        return player;
    }
}
