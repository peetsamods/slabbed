package com.slabbed.test;

import com.slabbed.anchor.SlabAnchorAttachment;
import com.slabbed.config.SlabbedConfig;
import com.slabbed.mixed.MixedSlabEntity;
import com.slabbed.mixed.MixedSlabs;
import com.slabbed.util.SlabSupport;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class MixedSlabTest {
    @GameTest(structure = "fabric-gametest-api-v1:empty")
    public void differentMaterialsShareTheCellAndKeepTheirIdentity(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SlabbedConfig config = SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults()
                .withAutomaticSlabStacking(false));
        boolean oldFrozen = SlabAnchorAttachment.FROZEN_DY_ENABLED;
        SlabAnchorAttachment.FROZEN_DY_ENABLED = true;
        try {
            BlockPos pos = helper.absolutePos(new BlockPos(3, 5, 3));
            Block copperSlab = Blocks.CUT_COPPER_SLAB.waxed().unaffected();
            BlockState copper = copperSlab.defaultBlockState();
            level.setBlockAndUpdate(pos, copper);
            SlabAnchorAttachment.writePlacementDy(level, pos, -0.5d);
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            ItemStack stack = new ItemStack(Items.PURPUR_SLAB, 2);
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            BlockHitResult hit = new BlockHitResult(
                    new Vec3(pos.getX() + 0.5d, pos.getY(), pos.getZ() + 0.5d),
                    Direction.UP, pos, false);
            helper.assertTrue(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                    "Crouching while placing onto the open half should combine the slabs");
            BlockState mixed = level.getBlockState(pos);
            helper.assertTrue(mixed.is(MixedSlabs.BLOCK) && stack.getCount() == 1,
                    "The pair should occupy the original cell and consume exactly one slab");
            helper.assertTrue(SlabSupport.getYOffset(level, pos, mixed) == -0.5d,
                    "The pair should preserve the first slab's saved height");

            BlockEntity entity = level.getBlockEntity(pos);
            var update = entity.getUpdateTag(level.registryAccess());
            helper.assertTrue(update.contains("bottom") && update.contains("top")
                            && update.equals(entity.saveWithoutMetadata(level.registryAccess())),
                    "Client updates must include the same two materials as the saved slab");
            BlockEntity restored = BlockEntity.loadStatic(pos, mixed, entity.saveWithFullMetadata(level.registryAccess()),
                    level.registryAccess());
            helper.assertTrue(restored instanceof MixedSlabEntity, "The saved entity must reload as a mixed slab");
            MixedSlabEntity.Materials materials = ((MixedSlabEntity) restored).materials();
            helper.assertTrue(materials != null && materials.bottom().is(copperSlab)
                            && materials.bottom().getValue(SlabBlock.TYPE) == SlabType.BOTTOM
                            && materials.top().is(Blocks.PURPUR_SLAB)
                            && materials.top().getValue(SlabBlock.TYPE) == SlabType.TOP,
                    "Saving and loading should keep copper below purpur");
            var drops = Block.getDrops(mixed, level, pos, restored, null, ItemStack.EMPTY);
            helper.assertTrue(drops.size() == 2 && drops.get(0).is(copperSlab.asItem())
                            && drops.get(1).is(Items.PURPUR_SLAB),
                    "Breaking the pair should return both original slab items");

            SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults().withMixing(false));
            BlockPos separate = pos.south(2);
            level.setBlockAndUpdate(separate, Blocks.STONE_SLAB.defaultBlockState());
            ItemStack separateSlab = new ItemStack(Items.OAK_SLAB);
            player.setItemInHand(InteractionHand.MAIN_HAND, separateSlab);
            separateSlab.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(separate), Direction.UP, separate, false)));
            helper.assertTrue(level.getBlockState(separate).is(Blocks.STONE_SLAB)
                            && level.getBlockState(separate.above()).is(Blocks.OAK_SLAB)
                            && level.getBlockState(pos).is(MixedSlabs.BLOCK),
                    "Turning off mixing should preserve old pairs and place new slabs separately");
            SlabbedConfig.setActiveForTesting(SlabbedConfig.defaults().withAutomaticSlabStacking(false));
            BlockPos upper = pos.east(3);
            level.setBlockAndUpdate(upper, Blocks.PURPUR_SLAB.defaultBlockState()
                    .setValue(SlabBlock.TYPE, SlabType.TOP));
            ItemStack copperStack = new ItemStack(copperSlab);
            player.setItemInHand(InteractionHand.MAIN_HAND, copperStack);
            BlockHitResult underside = new BlockHitResult(Vec3.atCenterOf(upper),
                    Direction.DOWN, upper, false);
            helper.assertTrue(copperStack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                            underside)).consumesAction(), "Crouching under a top slab can fill its bottom half");
            helper.assertTrue(level.getBlockEntity(upper) instanceof MixedSlabEntity upperEntity
                            && upperEntity.materials() != null
                            && upperEntity.materials().bottom().is(copperSlab)
                            && upperEntity.materials().top().is(Blocks.PURPUR_SLAB) && copperStack.isEmpty(),
                    "The opposite placement order should keep the same two materials");
        } finally {
            SlabAnchorAttachment.FROZEN_DY_ENABLED = oldFrozen;
            SlabbedConfig.setActiveForTesting(config);
        }
        helper.succeed();
    }
}
