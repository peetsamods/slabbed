package com.slabbed.client.model;

import com.slabbed.mixed.MixedSlabEntity;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.function.Predicate;

/** Composes the two material models before the outer saved-height transform. */
public final class MixedSlabModel implements BlockStateModel {
    private final BlockStateModel fallback;

    public MixedSlabModel(BlockStateModel fallback) {
        this.fallback = fallback;
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
        fallback.collectParts(random, parts);
    }

    @Override
    public Material.Baked particleMaterial() {
        return fallback.particleMaterial();
    }

    @Override
    public int materialFlags() {
        return fallback.materialFlags();
    }

    @Override
    public void emitQuads(QuadEmitter emitter, BlockAndTintGetter view, BlockPos pos, BlockState state,
            RandomSource random, Predicate<Direction> cullTest) {
        MixedSlabEntity.Materials materials = view.getBlockEntity(pos) instanceof MixedSlabEntity entity
                ? entity.materials() : null;
        if (materials == null) {
            fallback.emitQuads(emitter, view, pos, state, random, cullTest);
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

    private static void emitHalf(QuadEmitter emitter, BlockAndTintGetter view, BlockPos pos, BlockState state,
            RandomSource random, Predicate<Direction> cullTest) {
        BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
        if (model instanceof OffsetBlockStateModel offset) {
            model = offset.unshiftedModel();
        }
        model.emitQuads(emitter, view, pos, state, random, cullTest);
    }
}
