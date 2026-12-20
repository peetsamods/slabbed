package com.slabbed.test;

import com.slabbed.test.support.TestConnections;
import com.slabbed.Slabbed;
import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.util.SlabSupport;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * An entity resting on a lowered block's drawn top is lit like the open air it visibly sits in
 * (maintainer ruling, 2026-09-03). Vanilla samples entity light at the cell containing the light
 * probe; a lowered opaque block keeps its state in that cell, so a cushion or dropped item on its
 * drawn top rendered black (live, 26.3-pre-1). The probe entity here is an armor stand, which every
 * version this jar serves has: the renderer's packed light for a stand on a lowered stone must equal
 * the packed light of the same stand on a flush stone beside it.
 *
 * <p>MUTATION that must redden this test: withhold {@code EntityLightProbeLoweredBandMixin}.
 */
public final class LoweredBandEntityLightClientGameTest implements FabricClientGameTest {

    private static final String CLIENT_GAMETEST_PASS =
            "CLIENT_GAMETEST | LoweredBandEntityLightClientGameTest | PASS";
    private static final double LOWERED_DY = -0.5d;
    private static final double EPSILON = 1.0e-9d;

    private record Fixture(UUID loweredProbe, UUID flushProbe, Vec3 towerFeet) {
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext singleplayer = ctx.worldBuilder()
                .setUseConsistentSettings(true)
                .create()) {
            TestConnections.waitForChunksDownload(singleplayer);
            ctx.waitFor(client -> client.level != null && client.player != null, 400);

            Fixture fixture = singleplayer.getServer().computeOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                ServerLevel level = server.overworld();
                BlockPos origin = player.blockPosition().relative(player.getDirection(), 3).above(2).immutable();
                return buildFixture(level, origin);
            });

            ctx.waitFor(client -> client.level != null
                    && findProbe(client.level, fixture.loweredProbe()) != null
                    && findProbe(client.level, fixture.flushProbe()) != null, 400);
            ctx.waitTicks(5);
            ctx.runOnClient(client -> {
                Entity lowered = findProbe(client.level, fixture.loweredProbe());
                Entity flush = findProbe(client.level, fixture.flushProbe());
                int loweredLight = packedLight(client, lowered);
                int flushLight = packedLight(client, flush);
                int loweredSky = LightCoordsUtil.sky(loweredLight);
                int flushSky = LightCoordsUtil.sky(flushLight);
                if (flushSky == 0) {
                    throw new AssertionError("control: a probe on a flush stone in the open must see sky light, got "
                            + describe(flushLight));
                }
                if (loweredLight != flushLight) {
                    throw new AssertionError("an entity on a lowered block's drawn top must be lit like the open air"
                            + " above it: lowered=" + describe(loweredLight) + " flush=" + describe(flushLight));
                }
            });
            verifyPlayerAboveDeepTower(ctx, singleplayer, fixture);
            Slabbed.LOGGER.info(CLIENT_GAMETEST_PASS);
        }
    }

    private static void verifyPlayerAboveDeepTower(
            ClientGameTestContext ctx, TestSingleplayerContext singleplayer, Fixture fixture
    ) {
        Vec3 feet = fixture.towerFeet();
        singleplayer.getServer().runOnServer(server ->
                server.getPlayerList().getPlayers().getFirst().teleportTo(feet.x, feet.y, feet.z));
        ctx.waitFor(client -> client.player != null && client.player.position().distanceToSqr(feet) < .01, 200);
        ctx.waitTicks(5);
        ctx.runOnClient(client -> {
            BlockPos probe = BlockPos.containing(client.player.getLightProbePosition(1.0f));
            if (client.level.getBrightness(LightLayer.SKY, probe) != 0) {
                throw new AssertionError("the tower fixture must place the player's probe in a dark grid cell");
            }
            int tower = packedLight(client, client.player);
            int flush = packedLight(client, findProbe(client.level, fixture.flushProbe()));
            if (LightCoordsUtil.sky(tower) != LightCoordsUtil.sky(flush)) {
                throw new AssertionError("a player above a deep lowered tower must see the same sky as the flush control: "
                        + describe(tower) + " versus " + describe(flush));
            }
        });
    }

    private static Fixture buildFixture(ServerLevel level, BlockPos origin) {
        BlockPos loweredStone = origin;
        BlockPos flushStone = origin.east(3);
        // Open air around both subjects, a slab under the lowered stone, plain ground under the control.
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-2, -3, -2), origin.offset(5, 4, 2))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        level.setBlock(loweredStone.below(2), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(loweredStone.below(),
                Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
                Block.UPDATE_ALL);
        level.setBlock(loweredStone, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        SlabAnchorAttachment.writePlacementDy(level, loweredStone, LOWERED_DY);
        double dy = SlabSupport.getYOffset(level, loweredStone, level.getBlockState(loweredStone));
        if (Math.abs(dy - LOWERED_DY) > EPSILON) {
            throw new AssertionError("server fixture: lowered stone must read " + LOWERED_DY + ", got " + dy);
        }
        level.setBlock(flushStone.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(flushStone, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);

        UUID lowered = spawnProbe(level, centerAtY(loweredStone.above(), loweredStone.getY() + 1.0 + LOWERED_DY));
        UUID flush = spawnProbe(level, centerAtY(flushStone.above(), flushStone.getY() + 1.0));
        BlockPos tower = origin.east(9);
        double height = 0.0d;
        for (int i = 0; i <= 20; i++) {
            boolean slab = i < 20 && i % 2 == 0;
            BlockPos cell = tower.above(i);
            level.setBlock(cell, (slab ? Blocks.OAK_SLAB : Blocks.STONE).defaultBlockState(), Block.UPDATE_ALL);
            SlabAnchorAttachment.writePlacementDy(level, cell, height - i);
            height += slab ? 0.5d : 1.0d;
        }
        return new Fixture(lowered, flush, centerAtY(tower, tower.getY() + height));
    }

    /** The cell's horizontal centre at an exact height (26.3's {@code Vec3.atCenterOfWithY}, spelled out for 26.2). */
    private static Vec3 centerAtY(BlockPos cell, double y) {
        return new Vec3(cell.getX() + 0.5, y, cell.getZ() + 0.5);
    }

    private static UUID spawnProbe(ServerLevel level, Vec3 pos) {
        ArmorStand probe = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
        if (probe == null) {
            throw new AssertionError("could not create the probe entity");
        }
        probe.setNoGravity(true);
        probe.snapTo(pos, 0.0f, 0.0f);
        level.addFreshEntity(probe);
        return probe.getUUID();
    }

    private static Entity findProbe(net.minecraft.world.level.Level level, UUID id) {
        if (level == null) {
            return null;
        }
        List<ArmorStand> all = level.getEntitiesOfClass(ArmorStand.class, new AABB(-3.0e7, -256, -3.0e7, 3.0e7, 512, 3.0e7));
        for (ArmorStand c : all) {
            if (c.getUUID().equals(id)) {
                return c;
            }
        }
        return null;
    }

    private static int packedLight(Minecraft client, Entity probe) {
        var renderer = client.getEntityRenderDispatcher().getRenderer(probe);
        return renderer.getPackedLightCoords(probe, 1.0f);
    }

    private static String describe(int packed) {
        return "packed=" + packed + " block=" + LightCoordsUtil.block(packed) + " sky=" + LightCoordsUtil.sky(packed);
    }
}
