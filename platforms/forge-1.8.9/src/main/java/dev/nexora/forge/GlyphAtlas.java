package dev.nexora.forge;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/** One font size rasterised into a sheet of white glyphs, so text can be drawn pixel for pixel. */
final class GlyphAtlas {
    /** Basic Latin, Latin-1, Russian and the punctuation the menus use. */
    private static final int[][] RANGES = {{32, 126}, {160, 255}, {0x400, 0x45F}, {0x2013, 0x2014}, {0x2018, 0x201D},
            {0x2022, 0x2022}, {0x2026, 0x2026}, {0x2039, 0x203A}};
    private static final int WIDTH = 1024, PAD = 2;

    static final class Glyph {
        int x, y, width;
        float advance;
    }

    final BufferedImage image;
    /** Height of every glyph cell, and the distance from the top of a cell to the baseline. */
    final int height, ascent;
    private final Map<Character, Glyph> glyphs = new HashMap<Character, Glyph>();

    GlyphAtlas(Font base, float pixels) {
        Font font = base.deriveFont(pixels);
        Graphics2D measure = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
        smooth(measure);
        FontMetrics metrics = measure.getFontMetrics(font);
        ascent = metrics.getMaxAscent() + 1;
        height = ascent + metrics.getMaxDescent() + 1;

        int penX = 0, penY = 0;
        for (int[] range : RANGES) {
            for (int code = range[0]; code <= range[1]; code++) {
                if (!font.canDisplay(code)) continue;
                Glyph glyph = new Glyph();
                String s = String.valueOf((char) code);
                glyph.advance = (float) font.getStringBounds(s, measure.getFontRenderContext()).getWidth();
                glyph.width = (int) Math.ceil(glyph.advance) + PAD * 2;
                if (penX + glyph.width > WIDTH) {
                    penX = 0;
                    penY += height + 1;
                }
                glyph.x = penX;
                glyph.y = penY;
                penX += glyph.width + 1;
                glyphs.put((char) code, glyph);
            }
        }
        measure.dispose();

        image = new BufferedImage(WIDTH, penY + height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        smooth(g);
        g.setFont(font);
        g.setColor(Color.WHITE);
        for (Map.Entry<Character, Glyph> e : glyphs.entrySet()) {
            Glyph glyph = e.getValue();
            g.drawString(String.valueOf(e.getKey().charValue()), glyph.x + PAD, glyph.y + ascent);
        }
        g.dispose();
        // Keep only the coverage, so the colour comes entirely from the tint.
        int[] pixelsArgb = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        for (int i = 0; i < pixelsArgb.length; i++) pixelsArgb[i] |= 0x00FFFFFF;
        image.setRGB(0, 0, image.getWidth(), image.getHeight(), pixelsArgb, 0, image.getWidth());
    }

    private static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }

    /** How far a glyph's cell starts left of the pen position. */
    int pad() { return PAD; }

    Glyph glyph(char c) { return glyphs.get(c); }

    boolean covers(String s) {
        for (int i = 0; i < s.length(); i++) if (!glyphs.containsKey(s.charAt(i))) return false;
        return true;
    }

    float width(String s) {
        float total = 0;
        for (int i = 0; i < s.length(); i++) total += glyphs.get(s.charAt(i)).advance;
        return total;
    }
}
