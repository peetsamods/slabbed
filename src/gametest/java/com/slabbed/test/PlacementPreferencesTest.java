package com.slabbed.test;

import com.mojang.authlib.GameProfile;
import com.slabbed.anchor.SlabPlacementHeightAttachment;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.network.PlacementRulesPayload;
import com.slabbed.util.SlabSupport;
import io.netty.buffer.Unpooled;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("slabbed")
@PrefixGameTestTemplate(false)
public final class PlacementPreferencesTest {
    @GameTest(template = "empty")
    public void automaticStackingCanBeDisabledForNewSlabs(GameTestHelper test) {
        SlabbedConfig previous = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults());
        try {
            BlockPos first = bottomSupport(test, 2);
            place(test, first, Items.OAK_SLAB);
            assertSeat(test, first.above(), -0.5d);
            SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults().withAutomaticSlabStacking(false));
            BlockPos next = bottomSupport(test, 5);
            place(test, next, Items.OAK_SLAB);
            assertSeat(test, next.above(), 0.0d);
            test.getLevel().removeBlock(first, false);
            assertSeat(test, first.above(), -0.5d);
        } finally {
            SlabbedConfig.setActiveForTesting(previous);
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public void blockExceptionsAndFullBlockRuleOnlySetNewHeights(GameTestHelper test) {
        SlabbedConfig defaults = SlabbedConfig.defaults();
        SlabbedConfig previous = SlabbedConfig.setActiveForTesting(defaults.withFullBlocks(false));
        try {
            BlockPos first = bottomSupport(test, 2);
            place(test, first, Items.STONE);
            assertSeat(test, first.above(), 0.0d);
            SlabbedConfig.setActiveForTesting(defaults.withSelection(false, Set.of(new ResourceLocation("minecraft", "stone"))));
            BlockPos excluded = bottomSupport(test, 5);
            place(test, excluded, Items.STONE);
            assertSeat(test, excluded.above(), 0.0d);
            BlockPos ordinary = bottomSupport(test, 8);
            place(test, ordinary, Items.COBBLESTONE);
            assertSeat(test, ordinary.above(), -0.5d);
            SlabbedConfig.setActiveForTesting(defaults.withSelection(true, Set.of(new ResourceLocation("minecraft", "stone"))));
            BlockPos included = bottomSupport(test, 11);
            place(test, included, Items.STONE);
            assertSeat(test, included.above(), -0.5d);
            assertSeat(test, first.above(), 0.0d);
        } finally {
            SlabbedConfig.setActiveForTesting(previous);
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public void potSeatCanKeepTheVanillaGap(GameTestHelper test) {
        SlabbedConfig defaults = SlabbedConfig.defaults();
        SlabbedConfig previous = SlabbedConfig.setActiveForTesting(defaults);
        try {
            BlockPos first = bottomSupport(test, 2);
            place(test, first, Items.FLOWER_POT);
            assertSeat(test, first.above(), -0.5d);
            SlabbedConfig.setActiveForTesting(defaults.withSeat(SlabbedConfig.PotSeat.VANILLA_FLOAT));
            BlockPos next = bottomSupport(test, 5);
            place(test, next, Items.FLOWER_POT);
            assertSeat(test, next.above(), 0.0d);
            assertSeat(test, first.above(), -0.5d);
        } finally {
            SlabbedConfig.setActiveForTesting(previous);
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public void waterCanPourAboveOrWaterlogAnUpperSlab(GameTestHelper test) {
        SlabbedConfig defaults = SlabbedConfig.defaults();
        SlabbedConfig previous = SlabbedConfig.setActiveForTesting(defaults);
        try {
            BlockPos first = upperSupport(test, 2);
            pour(test, first);
            test.assertTrue(test.getLevel().getFluidState(first.above()).is(Fluids.WATER),
                    "Top clicks should pour water above the slab");
            test.assertTrue(!test.getLevel().getBlockState(first).getValue(BlockStateProperties.WATERLOGGED),
                    "The original slab should remain dry");
            SlabbedConfig.setActiveForTesting(defaults.withPourAbove(false));
            BlockPos next = upperSupport(test, 8);
            pour(test, next);
            test.assertTrue(test.getLevel().getBlockState(next).getValue(BlockStateProperties.WATERLOGGED),
                    "Vanilla mode should waterlog the slab");
            test.assertTrue(test.getLevel().getFluidState(next.above()).isEmpty(),
                    "Vanilla mode should leave the cell above empty");
        } finally {
            SlabbedConfig.setActiveForTesting(previous);
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public void settingsSnapshotKeepsAllOptionsAndMissingBlockIds(GameTestHelper test) {
        SlabbedConfig rules = SlabbedConfig.defaults().withSeat(SlabbedConfig.PotSeat.VANILLA_FLOAT)
                .withAutomaticSlabStacking(false).withFullBlocks(false).withMixing(false).withPourAbove(false)
                .withSelection(true, Set.of(new ResourceLocation("missing", "a_slab")));
        var packet = new FriendlyByteBuf(Unpooled.buffer());
        try {
            new PlacementRulesPayload(rules).write(packet);
            test.assertTrue(PlacementRulesPayload.read(packet).rules().equals(rules) && !packet.isReadable(),
                    "The client snapshot should include all settings and stable block IDs");
        } finally {
            packet.release();
        }
        test.succeed();
    }

    private static BlockPos bottomSupport(GameTestHelper test, int x) {
        BlockPos pos = test.absolutePos(new BlockPos(x, 2, 4));
        test.getLevel().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        test.getLevel().setBlockAndUpdate(pos, Blocks.STONE_SLAB.defaultBlockState());
        return pos;
    }

    private static BlockPos upperSupport(GameTestHelper test, int x) {
        BlockPos pos = bottomSupport(test, x);
        test.getLevel().setBlockAndUpdate(pos, Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        return pos;
    }

    private static void place(GameTestHelper test, BlockPos support, Item item) {
        Player player = test.makeMockSurvivalPlayer();
        ItemStack stack = new ItemStack(item);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(support), Direction.UP, support, false);
        test.assertTrue(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "The real held-item placement should succeed");
    }

    private static void pour(GameTestHelper test, BlockPos slab) {
        var level = test.getLevel();
        Player player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "bucket-test"));
        player.setPos(slab.getX() + 0.5d, slab.getY() + 3.0d - player.getEyeHeight(), slab.getZ() + 0.5d);
        player.setXRot(90.0f);
        ItemStack bucket = new ItemStack(Items.WATER_BUCKET);
        player.setItemInHand(InteractionHand.MAIN_HAND, bucket);
        bucket.use(level, player, InteractionHand.MAIN_HAND);
    }

    private static void assertSeat(GameTestHelper test, BlockPos pos, double height) {
        var level = test.getLevel();
        double stored = SlabPlacementHeightAttachment.storedOffset(level, pos);
        test.assertTrue(Double.compare(stored, height) == 0
                        && Double.compare(SlabSupport.getYOffset(level, pos, level.getBlockState(pos)), height) == 0,
                "Expected stored and visible placement height " + height + ", got " + stored);
    }
}
