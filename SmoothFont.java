package dev.nexora.forge;

import java.awt.Font;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.opengl.GL11;

/**
 * The Inter typeface for 1.8.9. The game's own bitmap font turns uneven when scaled to anything but
 * whole multiples, so each size in use is rasterised at its exact pixel height. If that fails for
 * any reason, callers fall back to the game font.
 */
final class SmoothFont {
    private static final int MIN = 6, MAX = 96, CACHE = 40;

    private static final class Page {
        GlyphAtlas atlas;
        DynamicTexture texture;
    }

    private Font base;
    private boolean broken;
    private final Map<Integer, Page> pages = new LinkedHashMap<Integer, Page>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Integer, Page> eldest) {
            if (size() <= CACHE) return false;
            eldest.getValue().texture.deleteGlTexture();
            return true;
        }
    };

    private static int clamp(float pixels) { return Math.max(MIN, Math.min(MAX, Math.round(pixels))); }

    private Page page(int pixels) {
        if (broken) return null;
        Page page = pages.get(pixels);
        if (page != null) return page;
        try {
            if (base == null) {
                InputStream in = SmoothFont.class.getResourceAsStream("/assets/nexora/font/inter.ttf");
                try {
                    base = Font.createFont(Font.TRUETYPE_FONT, in);
                } finally {
                    if (in != null) in.close();
                }
            }
            page = new Page();
            page.atlas = new GlyphAtlas(base, pixels * 1.02f);
            page.texture = new DynamicTexture(page.atlas.image);
            pages.put(pixels, page);
            return page;
        } catch (Throwable failure) {
            broken = true;
            LogManager.getLogger("NEXORA").warn("Smooth font unavailable, using the game font", failure);
            return null;
        }
    }

    /** Width in pixels of text of the given pixel size, or -1 if the game font has to draw it. */
    float width(String s, float size) {
        int pixels = clamp(size);
        Page page = page(pixels);
        if (page == null || !page.atlas.covers(s)) return -1;
        return page.atlas.width(s) * size / pixels;
    }

    /** Draws with the top of the line at (x, y), in pixels. False if the game font has to draw it. */
    boolean draw(String s, float x, float y, float size, int argb) {
        int pixels = clamp(size);
        Page page = page(pixels);
        if (page == null || !page.atlas.covers(s)) return false;
        GlyphAtlas atlas = page.atlas;
        // 1 except for sizes outside the cached range, which are stretched.
        float stretch = Math.abs(size - pixels) <= 0.5f ? 1 : size / pixels;
        float sheetW = atlas.image.getWidth(), sheetH = atlas.image.getHeight();
        int top = Math.round(y + size * 0.87f - atlas.ascent * stretch);
        float pen = x;

        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(page.texture.getGlTextureId());
        GlStateManager.color(1f, 1f, 1f, 1f);
        Tessellator tessellator = Tessellator.getInstance();
        WorldRenderer buffer = tessellator.getWorldRenderer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        int a = argb >>> 24, r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        for (int i = 0; i < s.length(); i++) {
            GlyphAtlas.Glyph glyph = atlas.glyph(s.charAt(i));
            float left = Math.round(pen - atlas.pad() * stretch);
            float right = left + glyph.width * stretch, bottom = top + atlas.height * stretch;
            float u0 = glyph.x / sheetW, u1 = (glyph.x + glyph.width) / sheetW;
            float v0 = glyph.y / sheetH, v1 = (glyph.y + atlas.height) / sheetH;
            buffer.pos(left, bottom, 0).tex(u0, v1).color(r, g, b, a).endVertex();
            buffer.pos(right, bottom, 0).tex(u1, v1).color(r, g, b, a).endVertex();
            buffer.pos(right, top, 0).tex(u1, v0).color(r, g, b, a).endVertex();
            buffer.pos(left, top, 0).tex(u0, v0).color(r, g, b, a).endVertex();
            pen += glyph.advance * stretch;
        }
        tessellator.draw();
        return true;
    }
}
