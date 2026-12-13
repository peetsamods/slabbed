package com.slabbed.test;

import com.slabbed.anchor.SlabPlacementDyAttachment;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.mixed.MixedSlabEntity;
import com.slabbed.mixed.MixedSlabs;
import com.slabbed.util.SlabSupport;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.SlabType;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ItemUsageContext;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

public final class MixedSlabPlacementTest {
    @GameTest(structure = "fabric-gametest-api-v1:empty")
    public void mixedSlabsKeepBothMaterialsAndTheirPlacedHeight(TestContext test) {
        var rules = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults());
        try {
            var world = test.getWorld();
            var player = test.createMockPlayer(GameMode.SURVIVAL);
            player.setSneaking(true);
            BlockPos pos = test.getAbsolutePos(new BlockPos(4, 5, 4));
            world.setBlockState(pos, Blocks.WAXED_CUT_COPPER_SLAB.getDefaultState().with(SlabBlock.TYPE, SlabType.BOTTOM));
            SlabPlacementDyAttachment.writeBatch(world, Map.of(pos, Double.doubleToRawLongBits(-0.5d)));
            var stack = new ItemStack(Items.OAK_SLAB, 2);
            player.setStackInHand(Hand.MAIN_HAND, stack);
            var hit = new BlockHitResult(new Vec3d(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5),
                    Direction.UP, pos, false);
            test.assertTrue(stack.useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND, hit)).isAccepted(),
                    Text.literal("The join surface should accept the other slab"));
            var state = world.getBlockState(pos);
            test.assertTrue(state.isOf(MixedSlabs.BLOCK) && stack.getCount() == 1,
                    Text.literal("Two materials should fill the same cell and consume one item"));
            test.assertTrue(SlabSupport.getYOffset(world, pos, state) == -0.5d,
                    Text.literal("The original slab's visible location must be retained"));
            if (!(world.getBlockEntity(pos) instanceof MixedSlabEntity entity)) {
                test.throwGameTestException(Text.literal("Mixed slab block entity is missing"));
                return;
            }
            var registry = world.getRegistryManager();
            var loaded = BlockEntity.createFromNbt(pos, state, entity.createNbtWithIdentifyingData(registry), registry);
            if (!(loaded instanceof MixedSlabEntity restored) || restored.materials() == null) {
                test.throwGameTestException(Text.literal("Mixed slab block entity did not restore its materials"));
                return;
            }
            test.assertTrue(restored.materials().bottom().isOf(Blocks.WAXED_CUT_COPPER_SLAB)
                            && restored.materials().top().isOf(Blocks.OAK_SLAB),
                    Text.literal("Both materials should survive save and load"));
            var drops = Block.getDroppedStacks(state, world, pos, entity);
            test.assertTrue(drops.size() == 2 && drops.get(0).isOf(Items.WAXED_CUT_COPPER_SLAB)
                    && drops.get(1).isOf(Items.OAK_SLAB), Text.literal("Mining should recover both materials"));

            SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults().withMixing(false));
            BlockPos separate = pos.east(2);
            world.setBlockState(separate, Blocks.STONE_SLAB.getDefaultState());
            player.setStackInHand(Hand.MAIN_HAND, stack);
            var otherHit = new BlockHitResult(Vec3d.ofCenter(separate), Direction.UP, separate, false);
            stack.useOnBlock(new ItemUsageContext(player, Hand.MAIN_HAND, otherHit));
            test.assertTrue(world.getBlockState(separate).isOf(Blocks.STONE_SLAB)
                    && world.getBlockState(separate.up()).isOf(Blocks.OAK_SLAB),
                    Text.literal("Disabling mixed slabs should stack a new slab separately"));
            test.assertTrue(world.getBlockState(pos).isOf(MixedSlabs.BLOCK)
                    && SlabSupport.getYOffset(world, pos, state) == -0.5d,
                    Text.literal("Disabling mixed slabs must leave saved builds alone"));
        } finally {
            SlabbedConfig.setActiveForTesting(rules);
        }
        test.complete();
    }
}
