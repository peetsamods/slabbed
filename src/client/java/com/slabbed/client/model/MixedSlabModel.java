package com.slabbed.client.model;

import com.slabbed.mixed.MixedSlabEntity;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.blockview.v2.FabricBlockView;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.WrapperBakedModel;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;

/** Composes the two material models before the outer saved-height transform. */
public final class MixedSlabModel extends WrapperBakedModel {
    public MixedSlabModel(BakedModel fallback) {
        super(fallback);
    }

    @Override
    public void emitBlockQuads(QuadEmitter emitter, BlockRenderView view, BlockState state,
                               BlockPos pos, Supplier<Random> random, Predicate<Direction> cullTest) {
        FabricBlockView renderView = view;
        if (!(renderView.getBlockEntityRenderData(pos) instanceof MixedSlabEntity.Materials materials)) {
            wrapped.emitBlockQuads(emitter, view, state, pos, random, cullTest);
            return;
        }
        emitter.pushTransform(quad -> quad.y(0) != 0.5f || quad.y(1) != 0.5f
                || quad.y(2) != 0.5f || quad.y(3) != 0.5f);
        try {
            emitHalf(emitter, view, pos, materials.bottom(), random, cullTest);
            emitHalf(emitter, view, pos, materials.top(), random, cullTest);
        } finally {
            emitter.popTransform();
        }
    }

    private static void emitHalf(QuadEmitter emitter, BlockRenderView view, BlockPos pos,
                                 BlockState state, Supplier<Random> random,
                                 Predicate<Direction> cullTest) {
        BakedModel model = MinecraftClient.getInstance().getBlockRenderManager().getModel(state);
        if (model instanceof OffsetBlockStateModel offset) {
            model = offset.unshiftedModel();
        }
        model.emitBlockQuads(emitter, view, state, pos, random, cullTest);
    }
}
