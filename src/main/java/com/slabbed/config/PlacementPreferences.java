package com.slabbed.config;

import com.slabbed.compat.CompatHooks;
import com.slabbed.util.SlabSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Applies preferences while authoring a new placement; stored heights never depend on a setting. */
public final class PlacementPreferences {
    private PlacementPreferences() { }

    public static boolean keepGridHeight(Level level, BlockPos pos, Direction face, BlockState placed) {
        boolean slab = placed.getBlock() instanceof SlabBlock && placed.hasProperty(SlabBlock.TYPE);
        if ((slab && placed.getValue(SlabBlock.TYPE) == SlabType.DOUBLE)
                || CompatHooks.shouldSkipOffset(placed) || CompatHooks.handlesObjectOffset(level, pos, placed)) {
            return false;
        }
        SlabbedConfig rules = SlabbedConfig.effective(level);
        if (!rules.adjusts(placed)) {
            return true;
        }
        if ((rules.automaticSlabStacking() && rules.lowerFullBlocks()) || face != Direction.UP
                || !SlabSupport.isSupportingSlab(level, pos.below())) {
            return false;
        }
        return slab ? !rules.automaticSlabStacking()
                : !rules.lowerFullBlocks() && placed.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    public static double adjustedSeat(Level level, BlockPos pos, Direction face, BlockState placed, double seat) {
        if (keepGridHeight(level, pos, face, placed)) {
            return 0.0d;
        }
        if (!placed.is(Blocks.FLOWER_POT) || SlabbedConfig.effective(level).potSeat() != SlabbedConfig.PotSeat.VANILLA_FLOAT) {
            return seat;
        }
        BlockPos below = pos.below();
        BlockState support = level.getBlockState(below);
        if (!SlabSupport.isBottomSlab(support)) {
            return seat;
        }
        double height = SlabSupport.getYOffset(level, below, support);
        return Math.abs(seat - (height - 0.5d)) <= 1.0e-9d ? height : seat;
    }
}
