package com.slabbed.test;

import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.util.SlabSupport;
import net.minecraft.test.GameTest;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.test.TestContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.world.GameMode;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Vec3d;

public final class SlabStackingOptionTest {
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void switchChangesFutureSlabStacksOnly(TestContext helper) {
        ServerWorld level = helper.getWorld();
        SlabbedConfig previousConfig = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults());
        boolean previousFrozenDy = SlabAnchorAttachment.FROZEN_DY_ENABLED;
        SlabAnchorAttachment.FROZEN_DY_ENABLED = true;
        try {
            BlockPos stacked = placeOnBottomSlab(helper, Items.OAK_SLAB, 1);
            assertDy(helper, level, stacked, -0.5d);

            SlabbedConfig.setActiveForTesting(SlabbedConfig.get().withAutomaticSlabStacking(false));
            BlockPos gridSlab = placeOnBottomSlab(helper, Items.OAK_SLAB, 3);
            assertDy(helper, level, gridSlab, 0.0d);
            assertDy(helper, level, stacked, -0.5d);
            assertDy(helper, level, placeOnBottomSlab(helper, Items.STONE, 5), -0.5d);

            BlockPos merge = bottomSlab(helper, 7);
            level.removeBlock(merge.down(), false);
            SlabAnchorAttachment.writePlacementDyBatch(level, java.util.Map.of(merge, Double.doubleToRawLongBits(-0.5d)));
            placeTop(helper, Items.STONE_SLAB, merge, merge.getY());
            helper.assertTrue(level.getBlockState(merge).get(SlabBlock.TYPE) == SlabType.DOUBLE,
                    "Same-material halves should still merge when stacking is off");
            assertDy(helper, level, merge, -0.5d);

            SlabbedConfig.setActiveForTesting(SlabbedConfig.get().withAutomaticSlabStacking(true));
            assertDy(helper, level, gridSlab, 0.0d);
        } finally {
            SlabAnchorAttachment.FROZEN_DY_ENABLED = previousFrozenDy;
            SlabbedConfig.setActiveForTesting(previousConfig);
        }
        helper.complete();
    }

    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void fullBlockSwitchKeepsNewBlocksAtGridHeight(TestContext helper) {
        var old = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults().withFullBlocks(false));
        boolean frozen = SlabAnchorAttachment.FROZEN_DY_ENABLED;
        SlabAnchorAttachment.FROZEN_DY_ENABLED = true;
        try {
            ServerWorld level = helper.getWorld();
            BlockPos stone = placeOnBottomSlab(helper, Items.STONE, 1);
            assertDy(helper, level, stone, 0.0d);
            assertDy(helper, level, placeOnBottomSlab(helper, Items.GLASS, 3), 0.0d);
            assertDy(helper, level, placeOnBottomSlab(helper, Items.OAK_SLAB, 5), -0.5d);
            SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults());
            level.removeBlock(stone.down(), false);
            assertDy(helper, level, stone, 0.0d);
        } finally {
            SlabAnchorAttachment.FROZEN_DY_ENABLED = frozen;
            SlabbedConfig.setActiveForTesting(old);
        }
        helper.complete();
    }

    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void exceptionsFilterNewPlacementsOnly(TestContext helper) {
        var ids = java.util.Set.of(net.minecraft.util.Identifier.of("minecraft:stone"),
                net.minecraft.util.Identifier.of("minecraft:oak_slab"));
        var old = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults().withSelection(false, ids));
        var level = helper.getWorld();
        boolean frozen = SlabAnchorAttachment.FROZEN_DY_ENABLED;
        SlabAnchorAttachment.FROZEN_DY_ENABLED = true;
        try {
            var excluded = placeOnBottomSlab(helper, Items.STONE, 1);
            assertDy(helper, level, excluded, 0.0);
            assertDy(helper, level, placeOnBottomSlab(helper, Items.OAK_SLAB, 3), 0.0);
            var lowered = placeOnBottomSlab(helper, Items.GLASS, 5);
            assertDy(helper, level, lowered, -0.5);
            SlabbedConfig.setActiveForTesting(SlabbedConfig.get().withSelection(true, ids));
            assertDy(helper, level, placeOnBottomSlab(helper, Items.STONE, 7), -0.5);
            assertDy(helper, level, placeOnBottomSlab(helper, Items.GLASS, 9), 0.0);
            level.removeBlock(lowered.down(), false);
            assertDy(helper, level, lowered, -0.5);
            assertDy(helper, level, excluded, 0.0);
            var merge = bottomSlab(helper, 11);
            placeTop(helper, Items.STONE_SLAB, merge, merge.getY() + 0.5);
            helper.assertTrue(level.getBlockState(merge).get(SlabBlock.TYPE) == SlabType.DOUBLE,
                    "An excluded slab must still merge with its other half");
        } finally {
            SlabAnchorAttachment.FROZEN_DY_ENABLED = frozen;
            SlabbedConfig.setActiveForTesting(old);
        }
        helper.complete();
    }

    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void flowerPotSwitchKeepsExistingSeats(TestContext helper) {
        boolean frozen = SlabAnchorAttachment.FROZEN_DY_ENABLED;
        var previous = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults());
        SlabAnchorAttachment.FROZEN_DY_ENABLED = true;
        try {
            var level = helper.getWorld();
            BlockPos flush = placeOnBottomSlab(helper, Items.FLOWER_POT, 1);
            assertDy(helper, level, flush, -0.5d);
            SlabbedConfig.setActiveForTesting(SlabbedConfig.get().withSeat(SlabbedConfig.PotSeat.VANILLA_FLOAT));
            BlockPos gap = placeOnBottomSlab(helper, Items.FLOWER_POT, 3);
            assertDy(helper, level, gap, 0.0d);
            assertDy(helper, level, flush, -0.5d);
            SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults());
            assertDy(helper, level, gap, 0.0d);
        } finally {
            SlabAnchorAttachment.FROZEN_DY_ENABLED = frozen;
            SlabbedConfig.setActiveForTesting(previous);
        }
        helper.complete();
    }

    private static BlockPos placeOnBottomSlab(TestContext helper, Item item, int x) {
        BlockPos support = bottomSlab(helper, x);
        placeTop(helper, item, support, support.getY() + 0.5d);
        return support.up();
    }

    private static BlockPos bottomSlab(TestContext helper, int x) {
        BlockPos pos = helper.getAbsolutePos(new BlockPos(x, 4, 3));
        helper.getWorld().setBlockState(pos.down(), Blocks.STONE.getDefaultState());
        helper.getWorld().setBlockState(pos,
                Blocks.STONE_SLAB.getDefaultState().with(SlabBlock.TYPE, SlabType.BOTTOM));
        return pos;
    }

    private static void placeTop(TestContext helper, Item item, BlockPos owner, double y) {
        PlayerEntity player = helper.createMockPlayer(GameMode.SURVIVAL);
        ItemStack stack = new ItemStack(item);
        player.setStackInHand(Hand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(
                new Vec3d(owner.getX() + 0.5d, y, owner.getZ() + 0.5d),
                Direction.UP, owner, false);
        helper.assertTrue(stack.useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND, hit)).isAccepted(),
                "The top-face placement should succeed");
    }

    private static void assertDy(TestContext helper, ServerWorld level, BlockPos pos, double expected) {
        double stored = SlabAnchorAttachment.storedPlacementDy(level, pos);
        double visible = SlabSupport.getYOffset(level, pos, level.getBlockState(pos));
        helper.assertTrue(stored == expected && visible == expected,
                "Expected a stored and visible height of " + expected + ", got " + stored + " and " + visible);
    }
}
