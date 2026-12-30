package com.slabbed.test;

import com.slabbed.Slabbed;
import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.mixed.MixedSlabEntity;
import com.slabbed.mixed.MixedSlabs;
import com.slabbed.test.support.TestConnections;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.HashSet;
import java.util.Set;

public final class MixedSlabModelClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext world = ctx.worldBuilder().setUseConsistentSettings(true).create()) {
            TestConnections.waitForChunksDownload(world);
            BlockPos pair = world.getServer().computeOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = server.overworld();
                BlockPos pos = player.blockPosition().above(4).immutable();
                var bottom = Blocks.CUT_COPPER_SLAB.waxed().unaffected().defaultBlockState();
                var top = Blocks.PURPUR_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
                var mixed = MixedSlabs.BLOCK.defaultBlockState();
                level.setBlock(pos, mixed, Block.UPDATE_ALL);
                ((MixedSlabEntity) level.getBlockEntity(pos)).setMaterials(bottom, top);
                SlabAnchorAttachment.writePlacementDy(level, pos, -0.5d);
                level.sendBlockUpdated(pos, mixed, mixed, Block.UPDATE_CLIENTS);
                level.setBlock(pos.east(2), bottom, Block.UPDATE_ALL);
                level.setBlock(pos.east(4), top, Block.UPDATE_ALL);
                return pos;
            });
            ctx.waitFor(client -> client.level != null && client.level.getBlockEntity(pair)
                    instanceof MixedSlabEntity entity && entity.materials() != null
                    && SlabAnchorAttachment.storedPlacementDy(client.level, pair) == -0.5d
                    && client.level.getBlockState(pair.east(4)).is(Blocks.PURPUR_SLAB), 400);
            ctx.runOnClient(client -> {
                Set<String> bottom = textures(client, pair.east(2), 0.0f, 0.5f);
                Set<String> top = textures(client, pair.east(4), 0.5f, 1.0f);
                if (bottom.isEmpty() || top.isEmpty() || bottom.equals(top)
                        || !bottom.equals(textures(client, pair, -0.5f, 0.0f))
                        || !top.equals(textures(client, pair, 0.0f, 0.5f))) {
                    throw new AssertionError("The lowered mixed model must emit copper below purpur");
                }
                Slabbed.LOGGER.info("CLIENT_GAMETEST | MixedSlabModelClientGameTest | PASS");
            });
        }
    }

    private static Set<String> textures(Minecraft client, BlockPos pos, float fromY, float toY) {
        var state = client.level.getBlockState(pos);
        var model = client.getModelManager().getBlockStateModelSet().get(state);
        Set<String> result = new HashSet<>();
        var emitter = Renderer.get().quadEmitter(quad -> {
            if (quad.nominalFace() != Direction.EAST) {
                return;
            }
            float min = Float.POSITIVE_INFINITY;
            float max = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < 4; i++) {
                min = Math.min(min, quad.y(i));
                max = Math.max(max, quad.y(i));
            }
            if (min == fromY && max == toY) {
                for (int i = 0; i < 4; i++) {
                    result.add(quad.u(i) + "," + quad.v(i));
                }
            }
        });
        model.emitQuads(emitter, client.level, pos, state, RandomSource.create(0), face -> false);
        return result;
    }
}
