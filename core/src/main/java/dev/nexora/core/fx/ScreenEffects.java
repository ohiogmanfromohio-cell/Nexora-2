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
    private final Module bloom, marker, vignette, wash, hurt, bars, speedLines, flare, drops, grain;
    private double wet;
    private long lastDrop = -1;
    private float lastHealth = -1;
    private long hurtAt = -100000;
    private double lastX, lastY, lastZ, speed;
    private long lastLook = -1;

    public ScreenEffects(Nexora nx) {
        this.nx = nx;
        bloom = nx.modules.get("bloom"); marker = nx.modules.get("hit_marker");
        vignette = nx.modules.get("vignette"); wash = nx.modules.get("color_wash");
        hurt = nx.modules.get("hurt_flash"); bars = nx.modules.get("cinema_bars"); speedLines = nx.modules.get("speed_lines");
        flare = nx.modules.get("lens_flare"); drops = nx.modules.get("raindrops"); grain = nx.modules.get("film_grain");
    }

    public void hit(long nowMs) {
        hitAt = nowMs;
        nx.combo = nowMs - nx.comboAt < nx.modules.get("combo").num("timeout") * 1000 ? nx.combo + 1 : 1;
        nx.comboAt = nowMs;
    }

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

    /** Remembers health and position from frame to frame, so damage and speed can be noticed. */
    private void watch(long now) {
        float health = nx.platform.health();
        if (lastHealth >= 0 && health < lastHealth - 0.01f) hurtAt = now;
        lastHealth = health;
        double x = nx.platform.x(), y = nx.platform.y(), z = nx.platform.z();
        if (lastLook >= 0 && now > lastLook) {
            double dt = (now - lastLook) / 1000.0, dx = x - lastX, dz = z - lastZ, dy = y - lastY;
            double v = Math.sqrt(dx * dx + dz * dz + dy * dy) / Math.max(0.001, dt);
            // A jump across the map is not speed.
            if (v > 120) v = 0;
            speed += (v - speed) * Math.min(1, dt * 6);
        }
        lastX = x; lastY = y; lastZ = z; lastLook = now;
    }

    private void wash(Canvas c, float sw, float sh) {
        int one = tint(wash) & 0xFFFFFF;
        int alpha = (int) (wash.num("strength") * 255);
        if (!wash.on("gradient")) { c.rect(0, 0, sw, sh, (alpha << 24) | one); return; }
        int two = wash.color("color2", nx.prefs.accentColor()) & 0xFFFFFF, strips = 24;
        for (int i = 0; i < strips; i++)
            c.rect(0, sh * i / strips, sw, sh / strips + 1, (alpha << 24) | Canvas.mix(0xFF000000 | one, 0xFF000000 | two, (i + 0.5f) / strips) & 0xFFFFFF);
    }

    /** Frames of colour that sweep inwards from the edges: when hurt, and optionally while health is low. */
    private void hurtFlash(Canvas c, float sw, float sh, long now) {
        int color = tint(hurt) & 0xFFFFFF;
        float strength = (float) hurt.num("strength"), flash = 0;
        float t = (now - hurtAt) / (float) hurt.num("duration");
        if (t >= 0 && t < 1) flash = (1 - t) * (1 - t);
        float low = 0;
        if (hurt.on("low") && lastHealth > 0 && lastHealth <= hurt.num("threshold") * 2)
            low = 0.45f + 0.35f * (float) Math.sin(now / 1000.0 * 5.2);
        float level = Math.max(flash, low * 0.8f) * strength;
        if (level <= 0.01f) return;
        String style = hurt.pick("style");
        if (style.equals("Full")) { c.rect(0, 0, sw, sh, ((int) (level * 0.45f * 255) << 24) | color); return; }
        int steps = 14;
        float reach = style.equals("Corners") ? 0.3f : 0.2f;
        for (int i = 0; i < steps; i++) {
            float fade = 1 - (float) i / steps;
            int argb = ((int) (Math.min(1, level * 1.1f) * 255 * fade * fade) << 24) | color;
            float inX = sw * reach * i / steps, inY = sh * reach * i / steps, bx = sw * reach / steps, by = sh * reach / steps;
            if (style.equals("Corners")) {
                // Only the four corners: short pieces of each frame.
                float cw = sw * 0.35f, ch = sh * 0.35f;
                for (int sx = 0; sx < 2; sx++) for (int sy = 0; sy < 2; sy++) {
                    float x0 = sx == 0 ? inX : sw - inX - cw, y0 = sy == 0 ? inY : sh - inY - by;
                    c.rect(x0, y0, cw, by, argb);
                    float y1 = sy == 0 ? inY : sh - inY - ch, x1 = sx == 0 ? inX : sw - inX - bx;
                    c.rect(x1, y1, bx, ch, argb);
                }
                continue;
            }
            c.rect(inX, inY, sw - 2 * inX, by, argb);
            c.rect(inX, sh - inY - by, sw - 2 * inX, by, argb);
            c.rect(inX, inY + by, bx, sh - 2 * inY - 2 * by, argb);
            c.rect(sw - inX - bx, inY + by, bx, sh - 2 * inY - 2 * by, argb);
        }
    }

    /** Streaks that run inwards from the screen edge, longer and brighter the faster you move. */
    private void speedLines(Canvas c, float sw, float sh, long now) {
        double start = speedLines.num("start"), amount = speedLines.num("amount");
        double power = Math.max(0, Math.min(1, (speed - start) / (start * 0.8)));
        if (power <= 0.02) return;
        int color = tint(speedLines) & 0xFFFFFF;
        float cx = sw / 2, cy = sh / 2, diag = (float) Math.sqrt(cx * cx + cy * cy);
        for (int i = 0; i < amount; i++) {
            // Each line lives for a moment at a fixed angle, then moves on.
            double cycle = now / 220.0 + i * 7.3, slot = Math.floor(cycle), phase = cycle - slot;
            double angle = BodyEffects.hash((int) (slot * 13 + i), 341) * Math.PI * 2;
            float inner = diag * (0.62f + 0.18f * (float) BodyEffects.hash((int) slot + i, 342));
            float length = diag * (0.14f + 0.2f * (float) power) * (0.6f + 0.8f * (float) BodyEffects.hash((int) slot + i * 3, 343));
            float a0 = inner + length * (float) phase * 0.3f;
            float ax = cx + (float) Math.cos(angle) * a0 * 1.12f, ay = cy + (float) Math.sin(angle) * a0;
            float bx = cx + (float) Math.cos(angle) * (a0 + length) * 1.12f, by = cy + (float) Math.sin(angle) * (a0 + length);
            float fade = (float) Math.sin(Math.PI * phase) * (float) power * (float) speedLines.num("opacity");
            int mid = Canvas.alpha(0xFF000000 | color, fade * 0.35f), edge = Canvas.alpha(0xFF000000 | color, fade);
            float mx = (ax * 2 + bx) / 3, my = (ay * 2 + by) / 3;
            c.line(ax, ay, mx, my, 1.3f, mid);
            c.line(mx, my, bx, by, 1.6f, edge);
        }
    }

    /** Light streaks and soft rings that appear when the sun is in view. */
    private void lensFlare(Canvas c, float sw, float sh) {
        long clock = nx.platform.worldTime();
        if (clock < 0 || !nx.platform.overworld()) return;
        double angle = SkyMath.celestialAngle(clock, 0) * Math.PI * 2;
        double sx = -Math.sin(angle), sy = Math.cos(angle);
        double yaw = Math.toRadians(nx.platform.yaw()), pitch = Math.toRadians(nx.platform.pitch());
        double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        double ux = -rz * fy, uy = rz * fx - rx * fz;
        double depth = sx * fx + sy * fy;
        if (depth < 0.05) return;
        double tan = Math.tan(Math.toRadians(nx.platform.fov()) / 2), aspect = sw / sh;
        double ndcX = (sx * rx) / (depth * tan * aspect), ndcY = (sx * ux + sy * uy) / (depth * tan);
        double edge = Math.max(Math.abs(ndcX), Math.abs(ndcY));
        double seen = Math.max(0, Math.min(1, (1.25 - edge) / 0.25)) * Math.max(0, Math.min(1, (sy + 0.02) / 0.1));
        seen *= 1 - 0.8 * nx.platform.rain();
        double power = seen * flare.num("strength");
        if (power <= 0.02) return;
        float cx = (float) (sw / 2 * (1 + ndcX)), cy = (float) (sh / 2 * (1 - ndcY)), unit = sh * 0.07f * (float) flare.num("size");
        int color = tint(flare) & 0xFFFFFF;
        for (int i = 16; i >= 1; i--) {
            float rad = unit * (0.2f + 0.11f * i), fall = 1 - i / 17f;
            c.round(cx - rad, cy - rad, rad * 2, rad * 2, rad, Canvas.alpha(0xFF000000 | color, (float) power * 0.2f * fall * fall));
        }
        c.round(cx - unit * 0.25f, cy - unit * 0.25f, unit * 0.5f, unit * 0.5f, unit * 0.25f, Canvas.alpha(0xFFFFFFFF, (float) power * 0.6f));
        if (flare.on("streak")) {
            float len = sw * 0.35f * (float) flare.num("size");
            for (int i = 0; i < 12; i++) {
                float f = 1 - i / 12f;
                c.rect(cx - len * f, cy - 0.6f, len * 2 * f, 1.2f, Canvas.alpha(0xFF000000 | color, (float) power * 0.07f));
            }
        }
        if (flare.on("ghosts")) {
            float mx = sw / 2 - cx, my = sh / 2 - cy;
            float[] where = {0.35f, 0.7f, 1.15f, 1.6f}, radius = {0.9f, 0.55f, 1.3f, 0.7f}, fade = {0.5f, 0.7f, 0.4f, 0.5f};
            int[] tone = {0xFFB0D0, 0xB0E0FF, 0xFFE0A0, 0xC0FFC8};
            for (int i = 0; i < where.length; i++) {
                float gx = cx + mx * where[i], gy = cy + my * where[i], gr = unit * radius[i];
                c.outline(gx - gr, gy - gr, gr * 2, gr * 2, gr, Canvas.alpha(0xFF000000 | tone[i], (float) power * fade[i] * 1.1f));
                c.round(gx - gr * 0.6f, gy - gr * 0.6f, gr * 1.2f, gr * 1.2f, gr * 0.6f, Canvas.alpha(0xFF000000 | tone[i], (float) power * fade[i] * 0.3f));
            }
        }
    }

    /** Tiny specks that jump to new places about fifteen times a second. */
    private void filmGrain(Canvas c, float sw, float sh, long now) {
        int count = (int) grain.num("amount"), frame = (int) (now / 66);
        float size = Math.max(1, (float) grain.num("size") * sh / 360f), opacity = (float) grain.num("opacity");
        boolean warm = grain.on("tinted");
        for (int i = 0; i < count; i++) {
            float x = (float) BodyEffects.hash(i, frame * 3 + 1) * sw, y = (float) BodyEffects.hash(i, frame * 3 + 2) * sh;
            boolean light = BodyEffects.hash(i, frame * 3 + 3) > 0.5;
            int rgb = light ? (warm ? 0xFFE8CC : 0xFFFFFF) : (warm ? 0x30241A : 0x000000);
            c.rect(x, y, size, size, Canvas.alpha(0xFF000000 | rgb, opacity * (0.5f + 0.5f * (float) BodyEffects.hash(i, frame + 9))));
        }
    }

    /** Drops that swell on the glass and then run down it. They linger a while after the rain stops. */
    private void raindrops(Canvas c, float sw, float sh, long now) {
        double dt = lastDrop < 0 ? 0 : Math.min(0.25, (now - lastDrop) / 1000.0);
        lastDrop = now;
        double target = drops.on("rain_only") ? Math.min(1, nx.platform.rain() * 1.4) : 1;
        wet += (target - wet) * Math.min(1, dt * (target > wet ? 1.5 : 0.3));
        if (wet < 0.03) return;
        int count = (int) drops.num("amount"), color = tint(drops) & 0xFFFFFF;
        float scale = sh / 360f, size = (float) drops.num("size"), opacity = (float) (drops.num("opacity") * wet);
        for (int i = 0; i < count; i++) {
            double life = 4500 + 3000 * BodyEffects.hash(i, 171), cycle = now / life + BodyEffects.hash(i, 172), slot = Math.floor(cycle);
            float phase = (float) (cycle - slot);
            int seed = i * 41 + (int) slot;
            if (BodyEffects.hash(seed, 173) > wet + 0.1) continue;
            float x = (float) BodyEffects.hash(seed, 174) * sw, y0 = (float) BodyEffects.hash(seed, 175) * sh * 0.75f;
            float r = (1.6f + 3.2f * (float) BodyEffects.hash(seed, 176)) * size * scale;
            float grow = Math.min(1, phase / 0.15f), slide = Math.max(0, (phase - 0.55f) / 0.45f);
            float y = y0 + slide * slide * sh * 0.35f;
            float a = opacity * Math.min(1, (1 - phase) / 0.1f);
            if (a <= 0.02f) continue;
            if (slide > 0) c.line(x, y0, x, y, r * 0.45f, Canvas.alpha(0xFF000000 | color, a * 0.22f));
            float rr = r * grow;
            c.round(x - rr * 0.8f, y - rr, rr * 1.6f, rr * 2, rr * 0.8f, Canvas.alpha(0xFF000000 | color, a * 0.3f));
            c.outline(x - rr * 0.8f, y - rr, rr * 1.6f, rr * 2, rr * 0.8f, Canvas.alpha(0xFF000000 | color, a * 0.35f));
            c.rect(x - rr * 0.4f, y - rr * 0.55f, Math.max(1, rr * 0.35f), Math.max(1, rr * 0.35f), Canvas.alpha(0xFFFFFFFF, a * 0.75f));
        }
    }

    private int tint(Module m) { return m.color("color", nx.prefs.accentColor()); }

    public void render(Canvas c, float sw, float sh, long now) {
        nx.larp.advance(now);
        if (nx.effectsPaused()) return;
        watch(now);
        if (wash.enabled) wash(c, sw, sh);
        if (vignette.enabled) vignette(c, sw, sh);
        if (speedLines.enabled) speedLines(c, sw, sh, now);
        if (flare.enabled) lensFlare(c, sw, sh);
        if (drops.enabled) raindrops(c, sw, sh, now);
        if (grain.enabled) filmGrain(c, sw, sh, now);
        if (hurt.enabled) hurtFlash(c, sw, sh, now);
        if (bars.enabled) {
            float tall = sh * (float) bars.num("size");
            int shade = Canvas.alpha(0xFF000000 | (tint(bars) & 0xFFFFFF), (float) bars.num("opacity"));
            c.rect(0, 0, sw, tall, shade);
            c.rect(0, sh - tall, sw, tall, shade);
        }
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
