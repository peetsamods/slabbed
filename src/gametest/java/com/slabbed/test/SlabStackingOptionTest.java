package com.slabbed.test;

import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.util.SlabSupport;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class SlabStackingOptionTest {
    @GameTest(structure = "fabric-gametest-api-v1:empty")
    public void switchChangesFutureSlabStacksOnly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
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
            level.removeBlock(merge.below(), false);
            SlabAnchorAttachment.writePlacementDy(level, merge, -0.5d);
            placeTop(helper, Items.STONE_SLAB, merge, merge.getY());
            helper.assertTrue(level.getBlockState(merge).getValue(SlabBlock.TYPE) == SlabType.DOUBLE,
                    "Same-material halves should still merge when stacking is off");
            assertDy(helper, level, merge, -0.5d);

            SlabbedConfig.setActiveForTesting(SlabbedConfig.get().withAutomaticSlabStacking(true));
            assertDy(helper, level, gridSlab, 0.0d);
        } finally {
            SlabAnchorAttachment.FROZEN_DY_ENABLED = previousFrozenDy;
            SlabbedConfig.setActiveForTesting(previousConfig);
        }
        helper.succeed();
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty")
    public void fullBlockSwitchKeepsNewBlocksAtGridHeight(GameTestHelper helper) {
        var old = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults().withFullBlocks(false));
        boolean frozen = SlabAnchorAttachment.FROZEN_DY_ENABLED;
        SlabAnchorAttachment.FROZEN_DY_ENABLED = true;
        try {
            ServerLevel level = helper.getLevel();
            BlockPos stone = placeOnBottomSlab(helper, Items.STONE, 1);
            assertDy(helper, level, stone, 0.0d);
            assertDy(helper, level, placeOnBottomSlab(helper, Items.GLASS, 3), 0.0d);
            assertDy(helper, level, placeOnBottomSlab(helper, Items.OAK_SLAB, 5), -0.5d);
            SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults());
            level.removeBlock(stone.below(), false);
            assertDy(helper, level, stone, 0.0d);
        } finally {
            SlabAnchorAttachment.FROZEN_DY_ENABLED = frozen;
            SlabbedConfig.setActiveForTesting(old);
        }
        helper.succeed();
    }

    @GameTest(structure = "fabric-gametest-api-v1:empty")
    public void exceptionsFilterNewPlacementsOnly(GameTestHelper helper) {
        var ids = java.util.Set.of(net.minecraft.resources.Identifier.parse("minecraft:stone"),
                net.minecraft.resources.Identifier.parse("minecraft:oak_slab"));
        var old = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults().withSelection(false, ids));
        var level = helper.getLevel();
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
            level.removeBlock(lowered.below(), false);
            assertDy(helper, level, lowered, -0.5);
            assertDy(helper, level, excluded, 0.0);
            var merge = bottomSlab(helper, 11);
            placeTop(helper, Items.STONE_SLAB, merge, merge.getY() + 0.5);
            helper.assertTrue(level.getBlockState(merge).getValue(SlabBlock.TYPE) == SlabType.DOUBLE,
                    "An excluded slab must still merge with its other half");
        } finally {
            SlabAnchorAttachment.FROZEN_DY_ENABLED = frozen;
            SlabbedConfig.setActiveForTesting(old);
        }
        helper.succeed();
    }

    private static BlockPos placeOnBottomSlab(GameTestHelper helper, Item item, int x) {
        BlockPos support = bottomSlab(helper, x);
        placeTop(helper, item, support, support.getY() + 0.5d);
        return support.above();
    }

    private static BlockPos bottomSlab(GameTestHelper helper, int x) {
        BlockPos pos = helper.absolutePos(new BlockPos(x, 4, 3));
        helper.getLevel().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(pos,
                Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        return pos;
    }

    private static void placeTop(GameTestHelper helper, Item item, BlockPos owner, double y) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stack = new ItemStack(item);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(
                new Vec3(owner.getX() + 0.5d, y, owner.getZ() + 0.5d),
                Direction.UP, owner, false);
        helper.assertTrue(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "The top-face placement should succeed");
    }

    private static void assertDy(GameTestHelper helper, ServerLevel level, BlockPos pos, double expected) {
        double stored = SlabAnchorAttachment.storedPlacementDy(level, pos);
        double visible = SlabSupport.getYOffset(level, pos, level.getBlockState(pos));
        helper.assertTrue(stored == expected && visible == expected,
                "Expected a stored and visible height of " + expected + ", got " + stored + " and " + visible);
    }
}
