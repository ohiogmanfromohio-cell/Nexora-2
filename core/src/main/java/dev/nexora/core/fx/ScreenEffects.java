package dev.nexora.core.fx;

import dev.nexora.core.Module;
import java.util.List;
import dev.nexora.core.larp.Larp;
import dev.nexora.core.Nexora;
import dev.nexora.core.gui.Canvas;

/** The two cosmetics that belong on the screen rather than in the world: edge glow and hit marker. */
public final class ScreenEffects {
    private final Nexora nx;
    private float time;
    private long hitAt = -1;
    private final Module bloom, marker, vignette, wash;

    public ScreenEffects(Nexora nx) {
        this.nx = nx;
        bloom = nx.modules.get("bloom"); marker = nx.modules.get("hit_marker");
        vignette = nx.modules.get("vignette"); wash = nx.modules.get("color_wash");
    }

    public void hit(long nowMs) { hitAt = nowMs; }

    private static void marker(Canvas c, String style, float cx, float cy, float r, float thick, int col) {
        float in = r * 0.45f;
        if (style.equals("Ring")) {
            int steps = 28;
            for (int i = 0; i < steps; i++) {
                double a = i * Math.PI * 2 / steps, b = (i + 1) * Math.PI * 2 / steps;
                c.line(cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r,
                        cx + (float) Math.cos(b) * r, cy + (float) Math.sin(b) * r, thick, col);
            }
        } else if (style.equals("Plus")) {
            for (int side = -1; side <= 1; side += 2) {
                c.line(cx + side * in, cy, cx + side * r, cy, thick, col);
                c.line(cx, cy + side * in, cx, cy + side * r, thick, col);
            }
        } else if (style.equals("Corners")) {
            for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2) {
                c.line(cx + sx * r, cy + sy * r, cx + sx * in, cy + sy * r, thick, col);
                c.line(cx + sx * r, cy + sy * r, cx + sx * r, cy + sy * in, thick, col);
            }
        } else if (style.equals("Burst")) {
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                float from = i % 2 == 0 ? in : r * 0.7f, to = i % 2 == 0 ? r * 1.25f : r;
                c.line(cx + (float) Math.cos(a) * from, cy + (float) Math.sin(a) * from,
                        cx + (float) Math.cos(a) * to, cy + (float) Math.sin(a) * to, thick, col);
            }
        } else {
            for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2)
                c.line(cx + sx * in, cy + sy * in, cx + sx * r, cy + sy * r, thick, col);
        }
    }

    /** Soft shading from the edges inwards, built from thin frames that get fainter. */
    private void vignette(Canvas c, float sw, float sh) {
        int color = tint(vignette) & 0xFFFFFF, steps = 20;
        float strength = (float) vignette.num("strength");
        float stepX = sw * (float) vignette.num("size") / steps, stepY = sh * (float) vignette.num("size") / steps;
        for (int i = 0; i < steps; i++) {
            float fade = 1 - (float) i / steps;
            int argb = ((int) (strength * 255 * fade * fade) << 24) | color;
            float x = i * stepX, y = i * stepY;
            c.rect(x, y, sw - 2 * x, stepY, argb);
            c.rect(x, sh - y - stepY, sw - 2 * x, stepY, argb);
            c.rect(x, y + stepY, stepX, sh - 2 * y - 2 * stepY, argb);
            c.rect(sw - x - stepX, y + stepY, stepX, sh - 2 * y - 2 * stepY, argb);
        }
    }

    private int tint(Module m) { return m.color("color", nx.prefs.accentColor()); }

    public void render(Canvas c, float sw, float sh, long now) {
        nx.larp.advance(now);
        if (nx.effectsPaused()) return;
        if (wash.enabled) c.rect(0, 0, sw, sh, ((int) (wash.num("strength") * 255) << 24) | (tint(wash) & 0xFFFFFF));
        if (vignette.enabled) vignette(c, sw, sh);
        if (nx.modules.get("pay_day").enabled) payDay(c, nx, sw, sh, now);
        if (bloom.enabled && bloom.on("edge")) {
            int col = tint(bloom) & 0xFFFFFF;
            float k = (float) bloom.num("intensity") * nx.glowScale(now);
            for (int i = 0; i < 10; i++) {
                int a = (int) (k * 42 * (1 - i / 10f) * (1 - i / 10f));
                int argb = (a << 24) | col;
                float d = i * 4;
                c.rect(d, d, sw - 2 * d, 4, argb);
                c.rect(d, sh - d - 4, sw - 2 * d, 4, argb);
                c.rect(d, d + 4, 4, sh - 2 * d - 8, argb);
                c.rect(sw - d - 4, d + 4, 4, sh - 2 * d - 8, argb);
            }
        }
        if (marker.enabled && hitAt >= 0) {
            float t = (now - hitAt) / (float) marker.num("duration");
            if (t < 1) {
                int col = Canvas.alpha(tint(marker), 1 - t);
                // Popping starts small and eases out past the chosen size.
                float grow = marker.on("pop") ? 0.6f + 0.7f * (1 - (1 - t) * (1 - t)) : 1;
                marker(c, marker.pick("style"), sw / 2, sh / 2, (float) marker.num("size") * grow,
                        (float) marker.num("thickness"), col);
            }
        }
    }

    /** Pay Day pop-ups for pretend earnings and market alerts. Every one carries a FAKE or SIM tag. */
    private static void payDay(Canvas c, Nexora nx, float sw, float sh, long now) {
        List<Larp.Popup> popups = nx.larp.popups();
        for (int i = 0; i < popups.size(); i++) {
            Larp.Popup p = popups.get(popups.size() - 1 - i);
            float age = now - p.at;
            float in = Math.min(1, age / 180f), out = Math.min(1, (Larp.POPUP_MS - age) / 350f);
            float a = Math.max(0, Math.min(in, out));
            boolean alert = p.headline != null;
            String amount = alert ? p.headline : "+" + Larp.coins(p.amount) + " BTC";
            String tag = alert ? "SIM" : "FAKE";
            String reason = nx.lang.t(p.reason);
            float w = Math.max(118, 24 + Math.max(c.textWidth(amount, 10) + c.textWidth(tag, 6) + 10,
                    c.textWidth(reason, 7)));
            float x = (sw - w) / 2, y = sh * 0.17f + i * 31 - (1 - in) * 8;
            c.round(x, y, w, 27, 2, Canvas.alpha(0xE6121316, a));
            int edge = !alert ? 0xFFF7931A : p.headline.equals("REKT") ? 0xFFFF5566 : 0xFF35D07F;
            c.rect(x, y, 2, 27, Canvas.alpha(edge, a));
            c.text(amount, x + 10, y + 4.5f, 10, Canvas.alpha(alert ? edge : 0xFFFFC266, a));
            float tx = x + 14 + c.textWidth(amount, 10), tw = c.textWidth(tag, 6) + 6;
            c.round(tx, y + 5, tw, 9, 2, Canvas.alpha(0xFFF7931A, a));
            c.text(tag, tx + 3, y + 6.5f, 6, Canvas.alpha(0xFF0D0E11, a));
            c.text(reason, x + 10, y + 17, 7, Canvas.alpha(0xFFB4B9CA, a));
        }
    }
}
