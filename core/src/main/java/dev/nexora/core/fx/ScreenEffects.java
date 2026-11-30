package dev.nexora.core.fx;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;
import dev.nexora.core.gui.Canvas;

/** The two cosmetics that belong on the screen rather than in the world: edge glow and hit marker. */
public final class ScreenEffects {
    private final Nexora nx;
    private float time;
    private long hitAt = -1;
    private final Module bloom, marker;

    public ScreenEffects(Nexora nx) {
        this.nx = nx;
        bloom = nx.modules.get("bloom"); marker = nx.modules.get("hit_marker");
    }

    public void hit(long nowMs) { hitAt = nowMs; }

    private int tint(Module m) { return m.color("color", nx.prefs.accentColor()); }

    public void render(Canvas c, float sw, float sh, long now) {
        nx.larp.advance(now);
        if (nx.effectsPaused()) return;
        if (nx.modules.get("pay_day").enabled) PayDayArt.draw(c, nx, sw, sh, now);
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
                float r = (float) marker.num("size"), in = r * 0.45f, cx = sw / 2, cy = sh / 2;
                for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2)
                    c.line(cx + sx * in, cy + sy * in, cx + sx * r, cy + sy * r, 1.2f, col);
            }
        }
    }
}
