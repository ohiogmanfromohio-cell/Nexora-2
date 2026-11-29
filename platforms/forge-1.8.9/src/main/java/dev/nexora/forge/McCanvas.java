package dev.nexora.forge;

import dev.nexora.core.gui.Canvas;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

/**
 * Draws in physical pixels (independent of the GUI Scale option). One UI unit = k pixels.
 * Text uses SmoothFont; the vanilla font covers characters it does not have.
 */
final class McCanvas extends Canvas {
    private final SmoothFont smooth = new SmoothFont();
    /** The vanilla font is wider than Inter, so it is drawn slightly smaller to keep layouts intact. */
    private static final float FONT_DIVISOR = 10f;

    private static final class Gradient extends Gui {
        void draw(int x1, int y1, int x2, int y2, int top, int bottom) { drawGradientRect(x1, y1, x2, y2, top, bottom); }
    }

    private final Minecraft mc = Minecraft.getMinecraft();
    private final Gradient gradients = new Gradient();
    private final Deque<int[]> clips = new ArrayDeque<int[]>();
    private float k = 1;

    void begin(float unit) {
        k = unit;
        px = 1 / unit;
        float inverse = 1f / new ScaledResolution(mc).getScaleFactor();
        GlStateManager.pushMatrix();
        GlStateManager.scale(inverse, inverse, 1f);
        prepare();
    }

    void end() {
        clips.clear();
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GlStateManager.enableAlpha();
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.popMatrix();
    }

    /** Blending on and alpha test off, so faint shadows and fades are not discarded. */
    private void prepare() {
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.disableAlpha();
    }

    private int snap(float v) { return Math.round(v * k); }

    @Override public void rect(float x, float y, float w, float h, int argb) {
        if ((argb >>> 24) == 0) return;
        int x1 = snap(x), y1 = snap(y), x2 = snap(x + w), y2 = snap(y + h);
        if (x2 > x1 && y2 > y1) Gui.drawRect(x1, y1, x2, y2, argb);
    }

    @Override public void gradient(float x, float y, float w, float h, int top, int bottom) {
        prepare();
        gradients.draw(snap(x), snap(y), snap(x + w), snap(y + h), top, bottom);
        prepare();
    }

    @Override public void text(String s, float x, float y, float size, int argb) {
        // The vanilla renderer treats near-zero alpha as opaque.
        if ((argb >>> 24) < 8 || s.isEmpty()) return;
        prepare();
        if (smooth.draw(s, x * k, y * k, size * k, argb)) {
            prepare();
            return;
        }
        float scale = size * k / FONT_DIVISOR;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x * k, y * k + scale, 0f);
        GlStateManager.scale(scale, scale, 1f);
        mc.fontRendererObj.drawString(s, 0f, 0f, argb, false);
        GlStateManager.popMatrix();
        prepare();
    }

    @Override public float textWidth(String s, float size) {
        float width = smooth.width(s, size * k);
        if (width >= 0) return width / k;
        return mc.fontRendererObj.getStringWidth(s) * size / FONT_DIVISOR;
    }

    @Override public void pushClip(float x, float y, float w, float h) {
        int[] box = {snap(x), snap(y), snap(x + w), snap(y + h)};
        int[] parent = clips.peek();
        if (parent != null) {
            box[0] = Math.max(box[0], parent[0]); box[1] = Math.max(box[1], parent[1]);
            box[2] = Math.min(box[2], parent[2]); box[3] = Math.min(box[3], parent[3]);
        }
        clips.push(box);
        scissor(box);
    }

    @Override public void popClip() {
        clips.pop();
        if (clips.isEmpty()) GL11.glDisable(GL11.GL_SCISSOR_TEST);
        else scissor(clips.peek());
    }

    private void scissor(int[] b) {
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        // OpenGL's scissor origin is the bottom-left corner.
        GL11.glScissor(b[0], mc.displayHeight - b[3], Math.max(0, b[2] - b[0]), Math.max(0, b[3] - b[1]));
    }

    @Override public boolean head(String name, float x, float y, float size) {
        ResourceLocation skin = null;
        if (mc.thePlayer != null && name.equalsIgnoreCase(mc.getSession().getUsername())) {
            skin = mc.thePlayer.getLocationSkin();
        } else if (mc.getNetHandler() != null) {
            NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(name);
            if (info != null) skin = info.getLocationSkin();
        }
        if (skin == null) return false;
        prepare();
        mc.getTextureManager().bindTexture(skin);
        GlStateManager.color(1f, 1f, 1f, 1f);
        int s = snap(x + size) - snap(x);
        Gui.drawScaledCustomSizeModalRect(snap(x), snap(y), 8f, 8f, 8, 8, s, s, 64f, 64f);
        Gui.drawScaledCustomSizeModalRect(snap(x), snap(y), 40f, 8f, 8, 8, s, s, 64f, 64f);
        return true;
    }

    @Override public void skin(float x, float y, float pixel, boolean outerLayer) {
        AbstractClientPlayer player = mc.thePlayer;
        if (player == null) return;
        int arm = "slim".equals(player.getSkinType()) ? 3 : 4;
        prepare();
        mc.getTextureManager().bindTexture(player.getLocationSkin());
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x * k, y * k, 0f);
        GlStateManager.scale(pixel * k, pixel * k, 1f);
        // destination x, y, u, v, width, height
        part(4, 0, 8, 8, 8, 8);
        part(4, 8, 20, 20, 8, 12);
        part(4 - arm, 8, 44, 20, arm, 12);
        part(12, 8, 36, 52, arm, 12);
        part(4, 20, 4, 20, 4, 12);
        part(8, 20, 20, 52, 4, 12);
        if (outerLayer) {
            part(4, 0, 40, 8, 8, 8);
            part(4, 8, 20, 36, 8, 12);
            part(4 - arm, 8, 44, 36, arm, 12);
            part(12, 8, 52, 52, arm, 12);
            part(4, 20, 4, 36, 4, 12);
            part(8, 20, 4, 52, 4, 12);
        }
        GlStateManager.popMatrix();
    }

    private void part(int x, int y, int u, int v, int w, int h) {
        Gui.drawScaledCustomSizeModalRect(x, y, u, v, w, h, w, h, 64f, 64f);
    }
}
