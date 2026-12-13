package com.slabbed.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.Vector2f;
import net.minecraft.client.render.model.BlockStateModel;
import net.minecraft.client.render.model.BlockModelPart;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.block.BlockState;
import org.joml.Matrix3x2f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Small orthographic views of the active resource pack's baked blocks, including before world entry. */
final class SlabPreview {
    private final Map<BlockState, Model> cache = new IdentityHashMap<>();
    private record Model(BlockStateModel source, List<Face> faces) {}
    private record Face(Matrix3x2f transform, BakedQuad quad, float shade) {}

    void draw(DrawContext graphics, BlockState state, int x, int y, float size) {
        var source = MinecraftClient.getInstance().getBlockRenderManager().getModel(state);
        Model model = cache.get(state);
        if (model == null || model.source != source) {
            model = bake(source);
            cache.put(state, model);
        }
        var pose = graphics.getMatrices();
        pose.pushMatrix();
        pose.translate(x, y).scale(size);
        for (Face face : model.faces) {
            BakedQuad q = face.quad;
            pose.pushMatrix();
            pose.mul(face.transform);
            graphics.drawTexturedQuad(q.sprite().getAtlasId(), 0, 0, 1, 1,
                    Vector2f.getX(q.packedUV0()), Vector2f.getX(q.packedUV2()),
                    Vector2f.getY(q.packedUV0()), Vector2f.getY(q.packedUV2()));
            if (face.shade > 0) graphics.fill(0, 0, 1, 1, ((int) face.shade) << 24);
            pose.popMatrix();
        }
        pose.popMatrix();
    }

    private static float x(Vector3fc v) { return (v.x() - v.z()) * 0.71f; }
    private static float y(Vector3fc v) { return (v.x() + v.z() - 1) * 0.31f - v.y() * 0.9f; }

    private static Model bake(BlockStateModel source) {
        List<BlockModelPart> parts = new ArrayList<>();
        source.addParts(Random.create(42), parts);
        List<BakedQuad> quads = new ArrayList<>();
        for (var part : parts) {
            quads.addAll(part.getQuads(null));
            for (Direction side : Direction.values()) quads.addAll(part.getQuads(side));
        }
        quads.sort(Comparator.comparingDouble(q -> {
            Vector3fc a = q.position0(), b = q.position2();
            return a.x() + b.x() + a.z() + b.z() + 0.7 * (a.y() + b.y());
        }));
        List<Face> faces = new ArrayList<>();
        for (BakedQuad q : quads) {
            if (q.face().getDirection() != Direction.AxisDirection.POSITIVE) continue;
            // Use the two edges from vertex zero as the U and V axes, including rotated faces.
            boolean firstAlongU = Vector2f.getX(q.packedUV0()) != Vector2f.getX(q.packedUV1());
            Vector3fc a = q.position0(), u = q.getPosition(firstAlongU ? 1 : 3), v = q.getPosition(firstAlongU ? 3 : 1);
            Matrix3x2f transform = new Matrix3x2f(x(u) - x(a), y(u) - y(a), x(v) - x(a), y(v) - y(a), x(a), y(a));
            faces.add(new Face(transform, q, q.face() == Direction.UP ? 0 : q.face() == Direction.EAST ? 68 : 28));
        }
        return new Model(source, faces);
    }
}
