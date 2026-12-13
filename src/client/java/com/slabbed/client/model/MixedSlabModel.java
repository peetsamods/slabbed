package com.slabbed.client.model;

import com.slabbed.mixed.MixedSlabEntity;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.rendering.data.v1.RenderAttachedBlockView;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;

public final class MixedSlabModel extends ForwardingBakedModel {
    public MixedSlabModel(BakedModel fallback) {
        wrapped = fallback;
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public void emitBlockQuads(BlockRenderView view, BlockState state, BlockPos pos,
            Supplier<Random> random, RenderContext context) {
        Object data = view instanceof RenderAttachedBlockView attachments
                ? attachments.getBlockEntityRenderAttachment(pos) : null;
        if (!(data instanceof MixedSlabEntity.Materials materials)) {
            super.emitBlockQuads(view, state, pos, random, context);
            return;
        }
        // The outer model applies the saved height. The two inner models emit their own slab quads.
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
        if (model instanceof OffsetBlockStateModel offset) model = offset.getWrappedModel();
        if (model instanceof FabricBakedModel fabric) {
            fabric.emitBlockQuads(view, state, pos, random, context);
        } else {
            context.bakedModelConsumer().accept(model, state);
        }
    }
}
