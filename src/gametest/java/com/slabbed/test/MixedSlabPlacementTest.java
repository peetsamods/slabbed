package com.slabbed.test;

import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.mixed.MixedSlabEntity;
import com.slabbed.mixed.MixedSlabs;
import com.slabbed.util.SlabSupport;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.SlabType;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

public final class MixedSlabPlacementTest {
    @GameTest(templateName = "fabric-gametest-api-v1:empty")
    public void mixedSlabsKeepBothMaterialsAndTheirPlacedHeight(TestContext test) {
        boolean frozen = SlabAnchorAttachment.FROZEN_DY_ENABLED;
        var rules = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults());
        SlabAnchorAttachment.FROZEN_DY_ENABLED = false;
        try {
            var world = test.getWorld();
            var player = test.createMockPlayer(GameMode.SURVIVAL);
            player.setSneaking(true);
            BlockPos pos = test.getAbsolutePos(new BlockPos(4, 5, 4));
            world.setBlockState(pos, Blocks.WAXED_CUT_COPPER_SLAB.getDefaultState().with(SlabBlock.TYPE, SlabType.BOTTOM));
            SlabAnchorAttachment.writePlacementDyBatch(world, Map.of(pos, Double.doubleToRawLongBits(-0.5d)));
            SlabAnchorAttachment.markPostPolicyPlacements(world, List.of(pos));
            var stack = new ItemStack(Items.OAK_SLAB, 2);
            player.setStackInHand(Hand.MAIN_HAND, stack);
            var hit = new BlockHitResult(new Vec3d(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5),
                    Direction.UP, pos, false);
            test.assertTrue(stack.useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND, hit)).isAccepted(),
                    "The join surface should accept the other slab");
            var state = world.getBlockState(pos);
            test.assertTrue(state.isOf(MixedSlabs.BLOCK) && stack.getCount() == 1,
                    "Two materials should fill the same cell and consume one item");
            test.assertTrue(SlabAnchorAttachment.isModernPlacement(world, pos)
                            && SlabSupport.getYOffset(world, pos, state) == -0.5d,
                    "The original slab's visible location must be retained");
            if (!(world.getBlockEntity(pos) instanceof MixedSlabEntity entity)) {
                test.throwGameTestException("Mixed slab block entity is missing");
                return;
            }
            var registry = world.getRegistryManager();
            var loaded = BlockEntity.createFromNbt(pos, state, entity.createNbtWithId(registry), registry);
            if (!(loaded instanceof MixedSlabEntity restored) || restored.materials() == null) {
                test.throwGameTestException("Mixed slab block entity did not restore its materials");
                return;
            }
            test.assertTrue(restored.materials().bottom().isOf(Blocks.WAXED_CUT_COPPER_SLAB)
                            && restored.materials().top().isOf(Blocks.OAK_SLAB),
                    "Both materials should survive save and load");
            var drops = Block.getDroppedStacks(state, world, pos, entity);
            test.assertTrue(drops.size() == 2 && drops.get(0).isOf(Items.WAXED_CUT_COPPER_SLAB)
                    && drops.get(1).isOf(Items.OAK_SLAB), "Mining should recover both materials");

            SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults().withMixing(false));
            BlockPos separate = pos.east(2);
            world.setBlockState(separate, Blocks.STONE_SLAB.getDefaultState());
            player.setStackInHand(Hand.MAIN_HAND, stack);
            var otherHit = new BlockHitResult(Vec3d.ofCenter(separate), Direction.UP, separate, false);
            stack.useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND, otherHit));
            test.assertTrue(world.getBlockState(separate).isOf(Blocks.STONE_SLAB)
                    && world.getBlockState(separate.up()).isOf(Blocks.OAK_SLAB),
                    "Disabling mixed slabs should stack a new slab separately");
            test.assertTrue(world.getBlockState(pos).isOf(MixedSlabs.BLOCK)
                    && SlabSupport.getYOffset(world, pos, state) == -0.5d,
                    "Disabling mixed slabs must leave saved builds alone");
        } finally {
            SlabbedConfig.setActiveForTesting(rules);
            SlabAnchorAttachment.FROZEN_DY_ENABLED = frozen;
        }
        test.complete();
    }
}
