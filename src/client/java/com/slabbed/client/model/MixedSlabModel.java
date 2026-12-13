package com.slabbed.client.model;

import com.slabbed.mixed.MixedSlabEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import net.neoforged.neoforge.client.model.quad.MutableQuad;

/** Collects the original material parts before the enclosing model translates the completed cell. */
public final class MixedSlabModel extends DelegateBlockStateModel {
    public MixedSlabModel(BlockStateModel fallback) {
        super(fallback);
    }

    @Override
    public void collectParts(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random,
                             List<BlockStateModelPart> parts) {
        var entity = view.getBlockEntity(pos);
        if (!(entity instanceof MixedSlabEntity mixed) || mixed.materials() == null) {
            delegate.collectParts(view, pos, state, random, parts);
            return;
        }
        var materials = mixed.materials();
        List<BlockStateModelPart> halves = new ArrayList<>(4);
        collectHalf(view, pos, materials.bottom(), random, halves);
        collectHalf(view, pos, materials.top(), random, halves);

        var position = new MutableQuad();
        for (BlockStateModelPart part : halves) {
            var exterior = new QuadPart(part);
            QuadPart.forEachQuad(part, (face, quad) -> {
                if (!isSharedPlane(quad, position)) {
                    exterior.add(face, quad);
                }
            });
            parts.add(exterior);
        }
    }

    private static void collectHalf(BlockAndTintGetter view, BlockPos pos, BlockState state, RandomSource random,
                                    List<BlockStateModelPart> parts) {
        BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
        if (model instanceof OffsetBlockStateModel offset) {
            model = offset.wrapped();
        }
        model.collectParts(view, pos, state, random, parts);
    }

    private static boolean isSharedPlane(BakedQuad quad, MutableQuad position) {
        position.setFrom(quad);
        for (int corner = 0; corner < 4; corner++) {
            if (position.y(corner) != 0.5f) {
                return false;
            }
        }
        return true;
    }
}
