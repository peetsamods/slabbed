package com.slabbed.test;

import com.slabbed.Slabbed;
import com.slabbed.anchor.SlabPlacementDyAttachment;
import com.slabbed.mixed.MixedSlabEntity;
import com.slabbed.mixed.MixedSlabs;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.minecraft.client.MinecraftClient;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBlockStateModel;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.SlabType;

import java.util.HashSet;
import java.util.Set;

public final class MixedSlabModelClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext world = ctx.worldBuilder().setUseConsistentSettings(true).create()) {
            world.getClientWorld().waitForChunksDownload();
            BlockPos pair = world.getServer().computeOnServer(server -> {
                var player = server.getPlayerManager().getPlayerList().getFirst();
                var level = server.getOverworld();
                BlockPos pos = player.getBlockPos().up(4).toImmutable();
                var bottom = Blocks.WAXED_CUT_COPPER_SLAB.getDefaultState();
                var top = Blocks.PURPUR_SLAB.getDefaultState().with(SlabBlock.TYPE, SlabType.TOP);
                var mixed = MixedSlabs.BLOCK.getDefaultState();
                level.setBlockState(pos, mixed, Block.NOTIFY_ALL);
                ((MixedSlabEntity) level.getBlockEntity(pos)).setMaterials(bottom, top);
                SlabPlacementDyAttachment.record(level, pos, -0.5d);
                level.updateListeners(pos, mixed, mixed, Block.NOTIFY_LISTENERS);
                level.setBlockState(pos.east(2), bottom, Block.NOTIFY_ALL);
                level.setBlockState(pos.east(4), top, Block.NOTIFY_ALL);
                return pos;
            });
            ctx.waitFor(client -> client.world != null && client.world.getBlockEntity(pair)
                    instanceof MixedSlabEntity entity && entity.materials() != null
                    && SlabPlacementDyAttachment.storedDy(client.world, pair) == -0.5d
                    && client.world.getBlockState(pair.east(4)).isOf(Blocks.PURPUR_SLAB), 400);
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

    private static Set<String> textures(MinecraftClient client, BlockPos pos, float fromY, float toY) {
        var state = client.world.getBlockState(pos);
        var model = client.getBakedModelManager().getBlockModels().getModel(state);
        Set<String> result = new HashSet<>();
        if (!(model instanceof FabricBlockStateModel fabric) || Renderer.get() == null) {
            throw new AssertionError("The slab models require the Fabric renderer");
        }
        var mesh = Renderer.get().mutableMesh();
        fabric.emitQuads(mesh.emitter(), client.world, pos, state, Random.create(0), face -> false);
        mesh.forEachMutable(quad -> {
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
        return result;
    }
}
