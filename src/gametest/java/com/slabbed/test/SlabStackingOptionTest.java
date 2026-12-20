package com.slabbed.test;

import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.network.PersonalPlacementPayload;
import com.slabbed.util.SlabSupport;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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

    @GameTest(structure = "fabric-gametest-api-v1:empty")
    public void personalPlacementKeepsOtherPlayersAndExistingHeights(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SlabbedConfig priorConfig = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults());
        boolean priorFrozen = SlabAnchorAttachment.FROZEN_DY_ENABLED;
        SlabAnchorAttachment.FROZEN_DY_ENABLED = true;
        try {
            ServerPlayer personal = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
            ServerPlayer standard = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
            var personalConnection = attachConnection(personal, level);
            attachConnection(standard, level);
            personalConnection.slabbed$setVanillaPlacement(true);
            BlockPos personalSupport = bottomSlab(helper, 1);
            BlockPos standardSupport = bottomSlab(helper, 3);
            helper.assertTrue(useTop(personal, Items.STONE, personalSupport, 0.5d), "vanilla placement succeeds");
            helper.assertTrue(useTop(standard, Items.STONE, standardSupport, 0.5d), "normal placement succeeds");
            assertDy(helper, level, personalSupport.above(), 0.0d);
            assertDy(helper, level, standardSupport.above(), -0.5d);

            BlockPos loweredSlab = bottomSlab(helper, 5);
            level.removeBlock(loweredSlab.below(), false);
            SlabAnchorAttachment.writePlacementDy(level, loweredSlab, -0.5d);
            helper.assertTrue(useTop(personal, Items.STONE_SLAB, loweredSlab, 0.0d), "same-material merge succeeds");
            helper.assertTrue(level.getBlockState(loweredSlab).getValue(SlabBlock.TYPE) == SlabType.DOUBLE,
                    "same-material merge must remain in the original cell");
            assertDy(helper, level, loweredSlab, -0.5d);

            BlockPos blockedSupport = bottomSlab(helper, 7);
            BlockPos ceiling = blockedSupport.above(2);
            level.setBlockAndUpdate(ceiling, Blocks.OAK_PLANKS.defaultBlockState());
            SlabAnchorAttachment.writePlacementDy(level, ceiling, -0.5d);
            helper.assertTrue(!useTop(personal, Items.STONE, blockedSupport, 0.5d),
                    "a new grid block must not overlap an already lowered block");
            helper.assertTrue(level.getBlockState(blockedSupport.above()).isAir(), "refusal must leave the target empty");
            helper.assertTrue(personal.getMainHandItem().getCount() == 1, "refusal must preserve the item");
            assertDy(helper, level, ceiling, -0.5d);

            BlockPos differentSlab = bottomSlab(helper, 9);
            personal.setShiftKeyDown(true);
            helper.assertTrue(useTop(personal, Items.OAK_SLAB, differentSlab, 0.5d), "distinct slabs can stack normally");
            helper.assertTrue(level.getBlockState(differentSlab).is(Blocks.STONE_SLAB)
                            && level.getBlockState(differentSlab.above()).is(Blocks.OAK_SLAB),
                    "vanilla placement must keep differently colored slabs in separate cells");
            assertDy(helper, level, differentSlab.above(), 0.0d);
            personal.setShiftKeyDown(false);

            BlockPos candle = helper.absolutePos(new BlockPos(13, 4, 3));
            level.setBlockAndUpdate(candle.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(candle, Blocks.CANDLE.defaultBlockState());
            SlabAnchorAttachment.writePlacementDy(level, candle, -0.5d);
            helper.assertTrue(useTop(personal, Items.CANDLE, candle, -0.1d), "existing candles can gain a second candle");
            helper.assertTrue(level.getBlockState(candle).getValue(BlockStateProperties.CANDLES) == 2,
                    "the second candle must join the first in the same cell");
            assertDy(helper, level, candle, -0.5d);

            personalConnection.slabbed$setVanillaPlacement(false);
            level.removeBlock(personalSupport, false);
            level.removeBlock(standardSupport, false);
            assertDy(helper, level, personalSupport.above(), 0.0d);
            assertDy(helper, level, standardSupport.above(), -0.5d);
            BlockPos afterToggle = bottomSlab(helper, 11);
            helper.assertTrue(useTop(personal, Items.STONE, afterToggle, 0.5d), "regular placement resumes");
            assertDy(helper, level, afterToggle.above(), -0.5d);
        } finally {
            SlabAnchorAttachment.FROZEN_DY_ENABLED = priorFrozen;
            SlabbedConfig.setActiveForTesting(priorConfig);
        }
        helper.succeed();
    }

    private static PersonalPlacementPayload.ConnectionState attachConnection(ServerPlayer player, ServerLevel level) {
        if (player.connection == null) {
            player.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND),
                    player, CommonListenerCookie.createInitial(player.getGameProfile(), false));
        }
        return (PersonalPlacementPayload.ConnectionState) player.connection;
    }

    private static boolean useTop(Player player, Item item, BlockPos owner, double localY) {
        ItemStack stack = new ItemStack(item);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(new Vec3(owner.getX() + 0.5d, owner.getY() + localY, owner.getZ() + 0.5d),
                Direction.UP, owner, false);
        return stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction();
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
        helper.assertTrue(useTop(player, item, owner, y - owner.getY()), "The top-face placement should succeed");
    }

    private static void assertDy(GameTestHelper helper, ServerLevel level, BlockPos pos, double expected) {
        double stored = SlabAnchorAttachment.storedPlacementDy(level, pos);
        double visible = SlabSupport.getYOffset(level, pos, level.getBlockState(pos));
        helper.assertTrue(stored == expected && visible == expected,
                "Expected a stored and visible height of " + expected + ", got " + stored + " and " + visible);
    }
}
