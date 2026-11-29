package dev.nexora.fabric;

import dev.nexora.core.gui.Canvas;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Draws in physical pixels (independent of Minecraft's GUI Scale option). One UI unit = {@code k} pixels.
 * Edges are rounded individually so adjacent translucent shapes never gap or overlap.
 */
final class McCanvas extends Canvas {
    private static final Style FONT = Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of("nexora", "ui")));
    private static final float FONT_SIZE = 9f;

    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final Map<String, Text> texts = new HashMap<>();
    private final Map<String, Integer> widths = new HashMap<>();
    private DrawContext ctx;
    private float k = 1;

    void begin(DrawContext context, float unit) {
        ctx = context;
        k = unit;
        px = 1 / unit;
        float inverse = 1f / mc.getWindow().getScaleFactor();
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(inverse, inverse);
    }

    void end() {
        ctx.getMatrices().popMatrix();
        ctx = null;
    }

    /** Call after a resource reload so cached text widths are re-measured. */
    void invalidate() { texts.clear(); widths.clear(); }

    private int snap(float v) { return Math.round(v * k); }

    @Override public void rect(float x, float y, float w, float h, int argb) {
        if ((argb >>> 24) == 0) return;
        int x1 = snap(x), y1 = snap(y), x2 = snap(x + w), y2 = snap(y + h);
        if (x2 > x1 && y2 > y1) ctx.fill(x1, y1, x2, y2, argb);
    }

    @Override public void gradient(float x, float y, float w, float h, int top, int bottom) {
        ctx.fillGradient(snap(x), snap(y), snap(x + w), snap(y + h), top, bottom);
    }

    private Text styled(String s) {
        if (texts.size() > 1024) invalidate();
        return texts.computeIfAbsent(s, v -> Text.literal(v).setStyle(FONT));
    }

    @Override public void text(String s, float x, float y, float size, int argb) {
        // Minecraft treats near-zero alpha as opaque, so skip it.
        if ((argb >>> 24) < 8 || s.isEmpty()) return;
        float scale = size * k / FONT_SIZE;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x * k, y * k);
        ctx.getMatrices().scale(scale, scale);
        ctx.drawText(mc.textRenderer, styled(s), 0, 0, argb, false);
        ctx.getMatrices().popMatrix();
    }

    @Override public float textWidth(String s, float size) {
        Text t = styled(s);
        return widths.computeIfAbsent(s, v -> mc.textRenderer.getWidth(t)) * size / FONT_SIZE;
    }

    @Override public void pushClip(float x, float y, float w, float h) {
        ctx.enableScissor(snap(x), snap(y), snap(x + w), snap(y + h));
    }

    @Override public void popClip() { ctx.disableScissor(); }

    @Override public boolean head(String name, float x, float y, float size) {
        SkinTextures skin = null;
        if (mc.player != null && name.equalsIgnoreCase(mc.getSession().getUsername())) {
            skin = mc.player.getSkin();
        } else if (mc.getNetworkHandler() != null) {
            PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(name);
            if (entry != null) skin = entry.getSkinTextures();
        }
        if (skin == null) return false;
        PlayerSkinDrawer.draw(ctx, skin, snap(x), snap(y), snap(x + size) - snap(x));
        return true;
    }

    @Override public void skin(float x, float y, float pixel, boolean outerLayer) {
        if (mc.player == null) return;
        SkinTextures skin = mc.player.getSkin();
        Identifier tex = skin.body().texturePath();
        int arm = skin.model().name().equalsIgnoreCase("SLIM") ? 3 : 4;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x * k, y * k);
        ctx.getMatrices().scale(pixel * k, pixel * k);
        // destination x, y, u, v, width, height
        part(tex, 4, 0, 8, 8, 8, 8);
        part(tex, 4, 8, 20, 20, 8, 12);
        part(tex, 4 - arm, 8, 44, 20, arm, 12);
        part(tex, 12, 8, 36, 52, arm, 12);
        part(tex, 4, 20, 4, 20, 4, 12);
        part(tex, 8, 20, 20, 52, 4, 12);
        if (outerLayer) {
            part(tex, 4, 0, 40, 8, 8, 8);
            part(tex, 4, 8, 20, 36, 8, 12);
            part(tex, 4 - arm, 8, 44, 36, arm, 12);
            part(tex, 12, 8, 52, 52, arm, 12);
            part(tex, 4, 20, 4, 36, 4, 12);
            part(tex, 8, 20, 4, 52, 4, 12);
        }
        ctx.getMatrices().popMatrix();
    }

    private void part(Identifier tex, int x, int y, int u, int v, int w, int h) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, tex, x, y, u, v, w, h, 64, 64);
    }
}
