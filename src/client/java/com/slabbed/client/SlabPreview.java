package com.slabbed.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.model.BlockStateModel;
import net.minecraft.client.render.model.BlockModelPart;
import net.minecraft.client.render.model.BakedQuad;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.block.BlockState;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Small orthographic views of the active resource pack's baked blocks, including before world entry. */
final class SlabPreview {
    private final Map<BlockState, Model> cache = new IdentityHashMap<>();
    private record Model(BlockStateModel source, List<Face> faces) {}
    private record Face(Matrix3x2f transform, Identifier atlas, float u0, float u1, float v0, float v1,
                        float depth, int shade) {}

    void draw(DrawContext graphics, BlockState state, int x, int y, float size) {
        Renderer renderer = Renderer.get();
        if (renderer == null) return;
        var source = MinecraftClient.getInstance().getBlockRenderManager().getModel(state);
        Model model = cache.get(state);
        if (model == null || model.source != source) {
            model = bake(source, renderer);
            cache.put(state, model);
        }
        var pose = graphics.getMatrices();
        pose.pushMatrix();
        pose.translate(x, y).scale(size);
        for (Face face : model.faces) {
            pose.pushMatrix();
            pose.mul(face.transform);
            graphics.drawTexturedQuad(face.atlas, 0, 0, 1, 1, face.u0, face.u1, face.v0, face.v1);
            if (face.shade > 0) graphics.fill(0, 0, 1, 1, face.shade << 24);
            pose.popMatrix();
        }
        pose.popMatrix();
    }

    private static float x(QuadView quad, int i) { return (quad.x(i) - quad.z(i)) * 0.71f; }
    private static float y(QuadView quad, int i) {
        return (quad.x(i) + quad.z(i) - 1) * 0.31f - quad.y(i) * 0.9f;
    }

    private static Model bake(BlockStateModel source, Renderer renderer) {
        List<BlockModelPart> parts = new ArrayList<>();
        source.addParts(Random.create(42), parts);
        List<Face> faces = new ArrayList<>();
        var quad = renderer.mutableMesh().emitter();
        for (var part : parts) {
            addFaces(faces, quad, part.getQuads(null));
            for (Direction side : Direction.values()) addFaces(faces, quad, part.getQuads(side));
        }
        faces.sort(Comparator.comparingDouble(Face::depth));
        return new Model(source, faces);
    }

    private static void addFaces(List<Face> faces, QuadEmitter quad, List<BakedQuad> baked) {
        for (var face : baked) {
            Direction side = face.face();
            if (side.getDirection() != Direction.AxisDirection.POSITIVE) continue;
            quad.fromBakedQuad(face);
            boolean firstAlongU = quad.u(0) != quad.u(1);
            int u = firstAlongU ? 1 : 3;
            int v = firstAlongU ? 3 : 1;
            float x0 = x(quad, 0), y0 = y(quad, 0);
            var transform = new Matrix3x2f(x(quad, u) - x0, y(quad, u) - y0,
                    x(quad, v) - x0, y(quad, v) - y0, x0, y0);
            float depth = quad.x(0) + quad.x(2) + quad.z(0) + quad.z(2) + 0.7f * (quad.y(0) + quad.y(2));
            faces.add(new Face(transform, face.sprite().getAtlasId(), quad.u(0), quad.u(2), quad.v(0), quad.v(2),
                    depth, side == Direction.UP ? 0 : side == Direction.EAST ? 68 : 28));
        }
    }
}
