package com.slabbed.test;

import com.slabbed.Slabbed;
import com.slabbed.anchor.SlabPlacementDyAttachment;
import com.slabbed.network.ManualDyAdjustPayload;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public final class ManualDyKeybindClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (var game = context.worldBuilder().setUseConsistentSettings(true).create()) {
            game.getClientWorld().waitForChunksDownload();
            BlockPos target = game.getServer().computeOnServer(server -> {
                var player = server.getPlayerManager().getPlayerList().getFirst();
                BlockPos pos = player.getBlockPos().south(3).up();
                var world = server.getOverworld();
                world.setBlockState(pos, Blocks.STONE.getDefaultState(), Block.NOTIFY_ALL);
                SlabPlacementDyAttachment.record(world, pos, -0.5);
                return pos;
            });
            context.waitFor(client -> client.world != null && client.player != null
                    && SlabPlacementDyAttachment.storedDy(client.world, target) == -0.5
                    && ClientPlayNetworking.canSend(ManualDyAdjustPayload.TYPE), 400);
            context.runOnClient(client -> {
                var player = client.player;
                var eye = new Vec3d(target.getX() + 0.5, target.getY() + 0.25, target.getZ() - 2.0);
                player.refreshPositionAndAngles(eye.x, eye.y - player.getStandingEyeHeight(), eye.z, 0.0f, 0.0f);
                client.gameRenderer.updateCrosshairTarget(0.0f);
                if (!(client.crosshairTarget instanceof BlockHitResult hit) || !hit.getBlockPos().equals(target)) {
                    throw new AssertionError("The crosshair must target the lowered block before Raise");
                }
                var raise = Arrays.stream(client.options.allKeys)
                        .filter(key -> key.getTranslationKey().equals("key.slabbed.manual_dy_raise")).findFirst().orElseThrow();
                var key = InputUtil.Type.KEYSYM.createFromCode(GLFW.GLFW_KEY_F9);
                raise.setBoundKey(key);
                KeyBinding.updateKeysByCode();
                KeyBinding.onKeyPressed(key);
            });
            context.waitFor(client -> client.world != null
                    && SlabPlacementDyAttachment.storedDy(client.world, target) == 0.0, 400);
            game.getServer().runOnServer(server -> {
                if (SlabPlacementDyAttachment.storedDy(server.getOverworld(), target) != 0.0) {
                    throw new AssertionError("The key must change the server-owned stored height");
                }
            });
            Slabbed.LOGGER.info("CLIENT_GAMETEST | ManualDyKeybindClientGameTest | PASS");
        }
    }
}
