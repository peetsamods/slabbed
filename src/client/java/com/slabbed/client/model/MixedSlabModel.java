package com.slabbed.client.model;

import com.slabbed.mixed.MixedSlabEntity;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBlockStateModel;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.model.BlockModelPart;
import net.minecraft.client.render.model.BlockStateModel;
import net.minecraft.client.texture.Sprite;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;

/** Composes the two material models before the outer saved-height transform. */
public final class MixedSlabModel implements BlockStateModel, FabricBlockStateModel {
    private final BlockStateModel fallback;

    public MixedSlabModel(BlockStateModel fallback) {
        this.fallback = fallback;
    }

    @Override
    public void addParts(Random random, List<BlockModelPart> parts) {
        fallback.addParts(random, parts);
    }

    @Override
    public Sprite particleSprite() {
        return fallback.particleSprite();
    }

    @Override
    public void emitQuads(QuadEmitter emitter, BlockRenderView view, BlockPos pos, BlockState state,
                          Random random, Predicate<Direction> cullTest) {
        var materials = view.getBlockEntity(pos) instanceof MixedSlabEntity entity ? entity.materials() : null;
        if (materials == null) {
            ((FabricBlockStateModel) fallback).emitQuads(emitter, view, pos, state, random, cullTest);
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

    private static void emitHalf(QuadEmitter emitter, BlockRenderView view, BlockPos pos, BlockState state,
                                 Random random, Predicate<Direction> cullTest) {
        BlockStateModel model = MinecraftClient.getInstance().getBlockRenderManager().getModel(state);
        if (model instanceof OffsetBlockStateModel offset) {
            model = offset.unshiftedModel();
        }
        ((FabricBlockStateModel) model).emitQuads(emitter, view, pos, state, random, cullTest);
    }
}
