package com.slabbed.client.model;

import com.slabbed.mixed.MixedSlabEntity;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.blockview.v2.FabricBlockView;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;

/** Composes the two material models before the outer saved-height transform. */
public final class MixedSlabModel extends ForwardingBakedModel {
    public MixedSlabModel(BakedModel fallback) {
        this.wrapped = fallback;
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public void emitBlockQuads(BlockRenderView view, BlockState state, BlockPos pos,
                               Supplier<Random> random, RenderContext context) {
        FabricBlockView renderView = view;
        if (!(renderView.getBlockEntityRenderData(pos) instanceof MixedSlabEntity.Materials materials)) {
            ((FabricBakedModel) wrapped).emitBlockQuads(view, state, pos, random, context);
            return;
        }
        context.pushTransform(quad -> quad.y(0) != 0.5f || quad.y(1) != 0.5f
                || quad.y(2) != 0.5f || quad.y(3) != 0.5f);
        try {
            emitHalf(view, materials.bottom(), pos, random, context);
            emitHalf(view, materials.top(), pos, random, context);
        } finally {
            context.popTransform();
        }
    }

    private static void emitHalf(BlockRenderView view, BlockState state, BlockPos pos,
                                 Supplier<Random> random, RenderContext context) {
        BakedModel model = MinecraftClient.getInstance().getBlockRenderManager().getModel(state);
        if (model instanceof OffsetBlockStateModel offset) {
            model = offset.unshiftedModel();
        }
        ((FabricBakedModel) model).emitBlockQuads(view, state, pos, random, context);
    }
}
