package com.slabbed.test;

import com.mojang.authlib.GameProfile;
import com.slabbed.anchor.SlabPlacementHeightAttachment;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.mixed.MixedSlabEntity;
import com.slabbed.mixed.MixedSlabs;
import com.slabbed.network.ManualHeightAdjustment;
import com.slabbed.util.SlabSupport;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("slabbed")
@PrefixGameTestTemplate(false)
public final class MixedSlabPlacementTest {
    @GameTest(template = "empty")
    public void mixedMaterialsAndOriginalHeightSurviveSaveAndSupportRemoval(GameTestHelper test) {
        SlabbedConfig previous = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults());
        try {
            ServerLevel level = test.getLevel();
            BlockPos pos = fixture(test);
            var stack = new ItemStack(Items.OAK_SLAB, 2);
            test.assertTrue(stack.useOn(context(test, pos, stack)).consumesAction(), "A crouched join should succeed");
            var state = level.getBlockState(pos);
            test.assertTrue(state.is(MixedSlabs.BLOCK.get()) && stack.getCount() == 1,
                    "The mixed placement should use one slab in the original cell");
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (!(blockEntity instanceof MixedSlabEntity mixed) || mixed.materials() == null) {
                test.fail("The mixed slab entity should contain both materials", pos);
                return;
            }
            BlockEntity reloaded = BlockEntity.loadStatic(pos, state, mixed.saveWithFullMetadata());
            test.assertTrue(reloaded instanceof MixedSlabEntity saved && mixed.materials().equals(saved.materials()),
                    "Both material halves should survive an NBT reload");
            test.assertTrue(mixed.materials().bottom().is(Blocks.WAXED_CUT_COPPER_SLAB)
                            && mixed.materials().top().is(Blocks.OAK_SLAB),
                    "The first slab should remain the bottom material");
            test.assertTrue(Block.getDrops(state, level, pos, mixed).size() == 2,
                    "Breaking a mixed slab should recover both materials");
            level.removeBlock(pos.below(), false);
            assertHeight(test, pos, -0.5d);
        } finally {
            SlabbedConfig.setActiveForTesting(previous);
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public void cancelledForgePlacementKeepsTheFirstSlabAndHeight(GameTestHelper test) {
        SlabbedConfig previous = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults());
        BlockPos pos = fixture(test);
        var veto = new PlacementVeto(test.getLevel(), pos);
        MinecraftForge.EVENT_BUS.register(veto);
        try {
            var stack = new ItemStack(Items.OAK_SLAB, 2);
            test.assertTrue(!stack.useOn(context(test, pos, stack)).consumesAction(),
                    "A Forge place cancellation must reject the mix");
            test.assertTrue(veto.seen && stack.getCount() == 2
                            && test.getLevel().getBlockState(pos).is(Blocks.WAXED_CUT_COPPER_SLAB),
                    "The Forge rollback must restore the original slab and item count");
            assertHeight(test, pos, -0.5d);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(veto);
            SlabbedConfig.setActiveForTesting(previous);
        }
        test.succeed();
    }

    @GameTest(template = "empty")
    public void aDirectHeightEditKeepsTheNewHeightWhenSupportChanges(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos pos = fixture(test);
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "height-test")) {
            @Override
            public boolean isCreative() {
                return true;
            }
        };
        player.setPos(pos.getX() + 1.5d, pos.getY(), pos.getZ() + 0.5d);
        var adjust = new ManualHeightAdjustment(pos, (byte) 1, Block.getId(level.getBlockState(pos)));
        test.assertTrue(adjust.apply(player) == ManualHeightAdjustment.Result.APPLIED,
                "One authorized key step should raise a saved block one half-block");
        assertHeight(test, pos, 0.0d);
        level.removeBlock(pos.below(), false);
        assertHeight(test, pos, 0.0d);
        test.succeed();
    }

    private static BlockPos fixture(GameTestHelper test) {
        var level = test.getLevel();
        BlockPos pos = test.absolutePos(new BlockPos(4, 4, 4));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE_SLAB.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.WAXED_CUT_COPPER_SLAB.defaultBlockState());
        test.assertTrue(SlabPlacementHeightAttachment.putHalfSteps(
                level.getChunkAt(pos), pos, -1), "The fixture must have an actual saved half-step");
        return pos;
    }

    private static UseOnContext context(GameTestHelper test, BlockPos pos, ItemStack stack) {
        Player player = test.makeMockSurvivalPlayer();
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(new Vec3(pos.getX() + 0.5d, pos.getY(), pos.getZ() + 0.5d),
                Direction.UP, pos, false);
        return new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
    }

    private static void assertHeight(GameTestHelper test, BlockPos pos, double expected) {
        var level = test.getLevel();
        double stored = SlabPlacementHeightAttachment.storedOffset(level, pos);
        double visible = SlabSupport.getYOffset(level, pos, level.getBlockState(pos));
        test.assertTrue(Double.compare(stored, expected) == 0 && Double.compare(visible, expected) == 0,
                "The stored and visible heights should be " + expected + " but were " + stored + " and " + visible);
    }

    public static final class PlacementVeto {
        private final ServerLevel level;
        private final BlockPos pos;
        private boolean seen;

        public PlacementVeto(ServerLevel level, BlockPos pos) {
            this.level = level;
            this.pos = pos;
        }

        @SubscribeEvent
        public void onPlace(BlockEvent.EntityPlaceEvent event) {
            if (event.getLevel() == level && event.getPos().equals(pos)) {
                seen = true;
                event.setCanceled(true);
            }
        }
    }
}
