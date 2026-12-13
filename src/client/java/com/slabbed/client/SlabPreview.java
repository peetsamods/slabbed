package com.slabbed.client;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.BlockState;

/** Draws the block model selected by the active resource packs. */
final class SlabPreview {
    private SlabPreview() { }

    static void draw(GuiGraphics context, BlockState state, int x, int y, float scale) {
        context.flush();
        var matrices = context.pose();
        matrices.pushPose();
        try {
            matrices.translate(x, y, 90.0f);
            matrices.scale(scale, -scale, scale);
            matrices.mulPose(Axis.XP.rotationDegrees(28.0f));
            matrices.mulPose(Axis.YP.rotationDegrees(45.0f));
            matrices.translate(-0.5f, 0.0f, -0.5f);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, matrices,
                    context.bufferSource(), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY);
            context.flush();
        } finally {
            matrices.popPose();
        }
    }
}
