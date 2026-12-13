package com.slabbed.test;

import com.mojang.authlib.GameProfile;
import com.slabbed.config.SlabbedConfig;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.property.Properties;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;

import java.util.UUID;

public final class UpperSlabWaterPlacementTest {
    @GameTest(structure = "fabric-gametest-api-v1:empty")
    public void topClickPoursAndCollectsAboveUpperSlab(TestContext context) {
        var previous = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults());
        try {
            BlockPos pos = upperSlab(context);
            PlayerEntity player = playerAbove(context, pos);
            useBucket(player, Items.WATER_BUCKET);
            context.assertTrue(context.getWorld().getFluidState(pos.up()).isStill(), Text.literal("Expected source above the slab"));
            context.assertTrue(context.getWorld().getFluidState(pos).isEmpty(), Text.literal("The slab should stay dry"));
            useBucket(player, Items.BUCKET);
            context.assertTrue(context.getWorld().getFluidState(pos.up()).isEmpty(), Text.literal("Expected to collect the source"));
            context.assertTrue(context.getWorld().getBlockState(pos).isOf(Blocks.STONE_SLAB), Text.literal("The slab must remain"));
        } finally {
            SlabbedConfig.setActiveForTesting(previous);
        }
        context.complete();
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty")
    public void disabledRuleWaterlogsTheUpperSlab(TestContext context) {
        var previous = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults().withPourAbove(false));
        try {
            BlockPos pos = upperSlab(context);
            useBucket(playerAbove(context, pos), Items.WATER_BUCKET);
            context.assertTrue(context.getWorld().getBlockState(pos).get(Properties.WATERLOGGED),
                    Text.literal("Vanilla waterlogging should fill the slab"));
            context.assertTrue(context.getWorld().getFluidState(pos.up()).isEmpty(), Text.literal("The cell above should stay dry"));
        } finally {
            SlabbedConfig.setActiveForTesting(previous);
        }
        context.complete();
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty")
    public void sideClicksStillWaterlogTheUpperSlab(TestContext context) {
        var previous = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults());
        try {
            BlockPos pos = upperSlab(context);
            PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
            double eyeOffset = player.getEyePos().y - player.getY();
            player.setPosition(pos.getX() - 1.5d, pos.getY() + 0.75d - eyeOffset, pos.getZ() + 0.5d);
            player.setYaw(-90.0f);
            player.setPitch(0.0f);
            useBucket(player, Items.WATER_BUCKET);
            context.assertTrue(context.getWorld().getBlockState(pos).get(Properties.WATERLOGGED),
                    Text.literal("A side click should fill the slab"));
            context.assertTrue(context.getWorld().getFluidState(pos.up()).isEmpty(), Text.literal("The cell above should stay dry"));
        } finally {
            SlabbedConfig.setActiveForTesting(previous);
        }
        context.complete();
    }

    private static BlockPos upperSlab(TestContext context) {
        BlockPos pos = context.getAbsolutePos(new BlockPos(4, 3, 4));
        context.getWorld().setBlockState(pos.down(), Blocks.STONE.getDefaultState());
        context.getWorld().setBlockState(pos, Blocks.STONE_SLAB.getDefaultState().with(SlabBlock.TYPE, SlabType.TOP));
        return pos;
    }

    private static PlayerEntity playerAbove(TestContext context, BlockPos pos) {
        var world = context.getWorld();
        // Vanilla's fill criterion requires a server player, even for a detached fixture.
        PlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                new GameProfile(UUID.randomUUID(), "bucket-test-player"), SyncedClientOptions.createDefault());
        double eyeOffset = player.getEyePos().y - player.getY();
        player.setPosition(pos.getX() + 0.5d, pos.getY() + 3.0d - eyeOffset, pos.getZ() + 0.5d);
        player.setPitch(90.0f);
        return player;
    }

    private static void useBucket(PlayerEntity player, Item bucket) {
        ItemStack stack = new ItemStack(bucket);
        player.setStackInHand(Hand.MAIN_HAND, stack);
        stack.use(player.getEntityWorld(), player, Hand.MAIN_HAND);
    }
}
