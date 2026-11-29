package dev.nexora.core.gui;

import dev.nexora.core.*;
import dev.nexora.core.Module;

/** Draws crosshairs, both in game and in the editor's previews. */
public final class CrosshairArt {
    private final Nexora nx;
    private final Module module;
    private String cachedName;
    private Setting.Pixels cached;

    public CrosshairArt(Nexora nx) { this.nx = nx; module = nx.modules.get("crosshair"); }

    private Setting.Pixels current() {
        String name = module.pick("style");
        if (!name.equals(cachedName)) { cachedName = name; cached = Crosshairs.pixels(module, name); }
        return cached;
    }

    /** Whether the vanilla crosshair should be hidden. A blank drawing never hides it. */
    public boolean replacesVanilla() { return module.enabled && !current().isEmpty(); }

    /** The in-game crosshair, centred on whole screen pixels. */
    public void render(Canvas c, float sw, float sh) {
        if (!replacesVanilla()) return;
        float cell = (float) module.num("scale") * c.px;
        float cx = sw / 2, cy = sh / 2;
        draw(c, current(), cx, cy, cell, module.color("color", nx.prefs.accentColor()),
                (float) module.num("opacity"), module.on("outline"));
        float charge = module.on("indicator") ? nx.platform.attackCooldown() : -1;
        if (charge >= 0 && charge < 1) {
            float w = 32 * c.px, h = 3 * c.px, y = cy + cell * Crosshairs.SIZE / 2 + 4 * c.px;
            c.rect(cx - w / 2, y, w, h, 0x66000000);
            c.rect(cx - w / 2, y, w * charge, h, 0xE6FFFFFF);
        }
    }

    public static void draw(Canvas c, Setting.Pixels p, float cx, float cy, float cell, int argb, float opacity, boolean outline) {
        int n = p.size;
        // Snap the top-left corner to a physical pixel so every cell has the same size.
        float x0 = Math.round((cx - cell * n / 2) / c.px) * c.px, y0 = Math.round((cy - cell * n / 2) / c.px) * c.px;
        if (outline) {
            int edge = Canvas.alpha(0xC0000000, opacity);
            float t = c.px;
            // Only the outer ring of empty space is darkened, so nothing is drawn twice under the colour.
            for (int y = -1; y <= n; y++) for (int x = -1; x <= n; x++) {
                if (p.get(x, y)) continue;
                float left = x0 + x * cell, top = y0 + y * cell;
                boolean l = p.get(x - 1, y), r = p.get(x + 1, y), u = p.get(x, y - 1), d = p.get(x, y + 1);
                if (l) c.rect(left, top, t, cell, edge);
                if (r) c.rect(left + cell - t, top, t, cell, edge);
                if (u) c.rect(left, top, cell, t, edge);
                if (d) c.rect(left, top + cell - t, cell, t, edge);
                if (!l && !u && p.get(x - 1, y - 1)) c.rect(left, top, t, t, edge);
                if (!r && !u && p.get(x + 1, y - 1)) c.rect(left + cell - t, top, t, t, edge);
                if (!l && !d && p.get(x - 1, y + 1)) c.rect(left, top + cell - t, t, t, edge);
                if (!r && !d && p.get(x + 1, y + 1)) c.rect(left + cell - t, top + cell - t, t, t, edge);
            }
        }
        int fill = Canvas.alpha(argb, opacity);
        for (int y = 0; y < n; y++) {
            int start = -1;
            for (int x = 0; x <= n; x++) {
                if (p.get(x, y)) { if (start < 0) start = x; }
                else if (start >= 0) {
                    c.rect(x0 + start * cell, y0 + y * cell, (x - start) * cell, cell, fill);
                    start = -1;
                }
            }
        }
    }
}
