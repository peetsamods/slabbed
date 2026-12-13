package com.slabbed.test;

import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.client.model.OffsetBlockStateModel;
import com.slabbed.mixed.MixedSlabEntity;
import com.slabbed.mixed.MixedSlabs;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

public final class MixedSlabClientProbe implements ClientModInitializer {
    private static final BlockPos MIXED = new BlockPos(4, 121, 6);
    private boolean requested;
    private boolean preparing;
    private boolean finished;
    private volatile boolean prepared;
    private volatile Throwable failure;
    private int ticks;
    private int visibleTicks;
    private boolean pressedRaise;

    @Override
    public void onInitializeClient() {
        if (!Boolean.getBoolean("slabbed.mixedSlabClientProbe")) return;
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (finished) return;
            try {
                tick(client);
            } catch (Throwable error) {
                error.printStackTrace();
                System.err.println("[MIXED_SLAB_CLIENT] RED " + error);
                finished = true;
                client.scheduleStop();
            }
        });
    }

    private void tick(MinecraftClient client) throws Exception {
        if (++ticks > 2400) throw new AssertionError("Mixed slab client proof timed out");
        if (failure != null) throw new AssertionError("Mixed slab fixture failed", failure);
        if (!requested && client.isFinishedLoading()) {
            if (client.world != null) throw new AssertionError("Existing world is protected");
            requested = true;
            OffsetBlockStateModel.resetFullMeshBoundsSample(MIXED);
            client.createIntegratedServerLoader().createAndStart("mixed-slab-proof",
                    new LevelInfo("Mixed Slab Proof", GameMode.CREATIVE, false, Difficulty.PEACEFUL,
                            true, new GameRules(DataConfiguration.SAFE_MODE.enabledFeatures()), DataConfiguration.SAFE_MODE),
                    new GeneratorOptions(0L, false, false),
                    registries -> registries.getOrThrow(RegistryKeys.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                            .value().createDimensionsRegistryHolder(),
                    null);
            return;
        }
        if (client.world == null || client.player == null || client.getServer() == null) return;
        client.options.pauseOnLostFocus = false;
        if (client.currentScreen != null) client.setScreen(null);
        if (!preparing) {
            preparing = true;
            var server = client.getServer();
            server.execute(() -> {
                try {
                    var world = server.getOverworld();
                    var player = world.getPlayers().getFirst();
                    player.teleport(world, 4.5, 120, 2, java.util.Set.of(), 0, 12, false);
                    player.getAbilities().flying = true;
                    player.sendAbilitiesUpdate();
                    world.setBlockState(MIXED.down(), Blocks.STONE_BRICK_SLAB.getDefaultState(), Block.NOTIFY_ALL);
                    world.setBlockState(MIXED, Blocks.WAXED_CUT_COPPER_SLAB.getDefaultState(), Block.NOTIFY_ALL);
                    SlabAnchorAttachment.writePlacementDyBatch(world, Map.of(MIXED, Double.doubleToRawLongBits(-0.5d)));
                    SlabAnchorAttachment.markPostPolicyPlacements(world, List.of(MIXED));
                    player.setSneaking(true);
                    var stack = new ItemStack(Items.OAK_SLAB);
                    player.setStackInHand(Hand.MAIN_HAND, stack);
                    var hit = new BlockHitResult(new Vec3d(MIXED.getX() + 0.5, MIXED.getY(), MIXED.getZ() + 0.5),
                            Direction.UP, MIXED, false);
                    if (!stack.useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND, hit)).isAccepted()
                            || !world.getBlockState(MIXED).isOf(MixedSlabs.BLOCK)) {
                        throw new AssertionError("The real placement did not create mixed slabs");
                    }
                    player.setSneaking(false);
                    prepared = true;
                } catch (Throwable error) {
                    failure = error;
                }
            });
            return;
        }
        if (!prepared || !(client.world.getBlockEntity(MIXED) instanceof MixedSlabEntity entity)
                || entity.materials() == null) return;
        if (!entity.materials().bottom().isOf(Blocks.WAXED_CUT_COPPER_SLAB)
                || !entity.materials().top().isOf(Blocks.OAK_SLAB)) {
            throw new AssertionError("The client did not receive both saved materials");
        }
        if (pressedRaise) {
            if (SlabAnchorAttachment.storedPlacementDy(client.world, MIXED) != 0.0d) return;
            System.out.println("[MANUAL_DY_CLIENT] GREEN Raise key applied one server-owned half-step");
            finished = true;
            client.scheduleStop();
            return;
        }
        var mesh = OffsetBlockStateModel.snapshotFullMeshBoundsSample();
        if (!mesh.seen() || mesh.totalQuadsSeen() == 0 || !mesh.blockId().equals("slabbed:mixed_slab")) return;
        if (Math.abs(mesh.dy() + 0.5) > 1.0e-6) return;
        if (Math.abs(mesh.minAfterY() + 0.5) > 1.0e-6 || Math.abs(mesh.maxAfterY() - 0.5) > 1.0e-6) {
            throw new AssertionError("Mixed slab mesh does not span both halves at the saved height: " + mesh);
        }
        if (++visibleTicks < 16) return;
        try (var screenshot = ScreenshotRecorder.takeScreenshot(client.getFramebuffer())) {
            screenshot.writeTo(client.runDirectory.toPath().resolve("mixed-slab-proof.png"));
        }
        System.out.println("[MIXED_SLAB_CLIENT] GREEN both materials rendered at the saved height");
        if (!(client.crosshairTarget instanceof BlockHitResult hit) || !hit.getBlockPos().equals(MIXED)) {
            throw new AssertionError("The crosshair must target the mixed slab before pressing Raise");
        }
        var raise = java.util.Arrays.stream(client.options.allKeys)
                .filter(key -> key.getTranslationKey().equals("key.slabbed.manual_dy_raise")).findFirst().orElseThrow();
        var key = InputUtil.Type.KEYSYM.createFromCode(GLFW.GLFW_KEY_F9);
        raise.setBoundKey(key);
        KeyBinding.updateKeysByCode();
        KeyBinding.onKeyPressed(key);
        pressedRaise = true;
    }
}
