package com.slabbed.client.model;

import com.slabbed.mixed.MixedSlabEntity;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/** Composes both material models before the surrounding height model translates their quads. */
public final class MixedSlabModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<MixedSlabEntity.Materials> MATERIALS = new ModelProperty<>();

    public MixedSlabModel(BakedModel model) {
        super(model);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        if (level.getBlockEntity(pos) instanceof MixedSlabEntity mixed) {
            MixedSlabEntity.Materials materials = mixed.materials();
            if (materials != null) {
                return data.derive().with(MATERIALS, materials).build();
            }
        }
        return data;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        var materials = data.get(MATERIALS);
        if (materials == null) {
            return super.getRenderTypes(state, random, data);
        }
        return ChunkRenderTypeSet.union(
                materialModel(materials.bottom()).getRenderTypes(materials.bottom(), random, ModelData.EMPTY),
                materialModel(materials.top()).getRenderTypes(materials.top(), random, ModelData.EMPTY));
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, @Nullable Direction side, RandomSource random,
                                    ModelData data, @Nullable RenderType renderType) {
        var materials = data.get(MATERIALS);
        if (materials == null) {
            return super.getQuads(state, side, random, data, renderType);
        }
        List<BakedQuad> quads = new ArrayList<>();
        appendHalf(quads, materials.bottom(), side, random, renderType);
        appendHalf(quads, materials.top(), side, random, renderType);
        return quads;
    }

    private static void appendHalf(List<BakedQuad> quads, BlockState material, @Nullable Direction side,
                                   RandomSource random, @Nullable RenderType renderType) {
        BakedModel model = materialModel(material);
        if (renderType != null && !model.getRenderTypes(material, random, ModelData.EMPTY).contains(renderType)) {
            return;
        }
        for (BakedQuad quad : model.getQuads(material, side, random, ModelData.EMPTY, renderType)) {
            if (!onSharedPlane(quad)) {
                quads.add(quad);
            }
        }
    }

    private static boolean onSharedPlane(BakedQuad quad) {
        int[] vertices = quad.getVertices();
        int stride = vertices.length / 4;
        for (int corner = 0; corner < 4; corner++) {
            if (Float.intBitsToFloat(vertices[corner * stride + 1]) != 0.5f) {
                return false;
            }
        }
        return true;
    }

    private static BakedModel materialModel(BlockState material) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(material);
        return model instanceof OffsetBlockStateModel offset ? offset.unshiftedModel() : model;
    }
}
