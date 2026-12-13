package com.slabbed.client;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.util.math.RotationAxis;

/** Draws the block model selected by the active resource packs. */
final class SlabPreview {
    private SlabPreview() { }

    static void draw(DrawContext context, BlockState state, int x, int y, float scale) {
        context.draw();
        var matrices = context.getMatrices();
        matrices.push();
        try {
            matrices.translate(x, y, 90.0f);
            matrices.scale(scale, -scale, scale);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(28.0f));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(45.0f));
            matrices.translate(-0.5f, 0.0f, -0.5f);
            MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(state, matrices,
                    context.getVertexConsumers(), LightmapTextureManager.MAX_LIGHT_COORDINATE,
                    OverlayTexture.DEFAULT_UV);
            context.draw();
        } finally {
            matrices.pop();
        }
    }
}
