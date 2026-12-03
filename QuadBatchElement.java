package dev.nexora.fabric;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.nexora.core.gui.QuadBatch;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.TextureSetup;
import org.joml.Matrix3x2f;

/**
 * Many coloured rectangles submitted as one GUI element. Minecraft compares every GUI element with
 * the ones before it to work out draw order, so thousands of separate fills stall the game.
 */
record QuadBatchElement(Matrix3x2f pose, int[] quads, ScreenRect scissorArea, ScreenRect bounds)
        implements SimpleGuiElementRenderState {
    @Override public RenderPipeline pipeline() { return RenderPipelines.GUI; }

    @Override public TextureSetup textureSetup() { return TextureSetup.empty(); }

    @Override public void setupVertices(VertexConsumer vertices) {
        for (int i = 0; i < quads.length; i += QuadBatch.STRIDE) {
            float x1 = quads[i], y1 = quads[i + 1], x2 = quads[i + 2], y2 = quads[i + 3];
            int top = quads[i + 4], bottom = quads[i + 5];
            vertices.vertex(pose, x1, y1).color(top);
            vertices.vertex(pose, x1, y2).color(bottom);
            vertices.vertex(pose, x2, y2).color(bottom);
            vertices.vertex(pose, x2, y1).color(top);
        }
    }
}
