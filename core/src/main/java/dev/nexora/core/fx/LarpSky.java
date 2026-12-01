package dev.nexora.core.fx;

import static dev.nexora.core.fx.Quads.argb;
import static dev.nexora.core.fx.Quads.clamp;
import static dev.nexora.core.fx.Quads.mix;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;

/** Bitcoin Larp's two big gags: a Bitcoin moon with a rocket, and the "laser eyes" meme. */
final class LarpSky {
    private static final double TAU = Math.PI * 2;
    private final Nexora nx;
    private final Quads q;
    final Module moon, lasers;
    private WorldView view;
    private double time;

    LarpSky(Nexora nx, Quads q) {
        this.nx = nx; this.q = q;
        moon = nx.modules.get("btc_moon"); lasers = nx.modules.get("laser_eyes");
    }

    void moon(WorldView v, double seconds) {
        view = v; time = seconds;
        if (!moon.enabled) return;
        double radius = WorldScene.skyRadius(view) * 0.97, size = radius * 0.075 * moon.num("size");
        double azimuth = -0.9, elevation = Math.toRadians(38);
        double mx = Math.cos(azimuth) * Math.cos(elevation) * radius, my = Math.sin(elevation) * radius,
                mz = Math.sin(azimuth) * Math.cos(elevation) * radius;
        q.glow(mx, my, mz, size * 2.2, argb(0xFFC45A, 0.32));
        q.disc(mx, my, mz, size, argb(0xE8A023, 1), 0, 0);
        q.disc(mx, my, mz, size * 0.82, argb(0xFFC247, 1), 0, 0);
        // A few darker craters, and then the currency sign on top.
        q.disc(mx, my, mz, size * 0.16, argb(0xD99318, 0.8), -size * 0.46, size * 0.3);
        q.disc(mx, my, mz, size * 0.1, argb(0xD99318, 0.8), size * 0.5, -size * 0.34);
        for (double[] s : Coins.BITCOIN) {
            double[] a = q.onFace(mx, my, mz, s[0] * size, s[1] * size), b = q.onFace(mx, my, mz, s[2] * size, s[3] * size);
            q.beam(a[0], a[1], a[2], b[0], b[1], b[2], size * 0.055, size * 0.055, argb(0xFFF4D2, 1), argb(0xFFF4D2, 1));
        }
        if (moon.on("rocket")) rocket(mx, my, mz, size);
    }

    /** Circles the moon; while the pretend price is pumping it flies up from the horizon instead. */
    private void rocket(double mx, double my, double mz, double size) {
        double[] now, soon;
        if (nx.larp.pumping()) {
            double t = (time * 0.22) % 1;
            now = launch(mx, my, mz, size, t);
            soon = launch(mx, my, mz, size, t + 0.03);
        } else {
            now = orbit(mx, my, mz, size, time * 0.45);
            soon = orbit(mx, my, mz, size, time * 0.45 + 0.08);
        }
        double dx = soon[0] - now[0], dy = soon[1] - now[1], dz = soon[2] - now[2];
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1e-6) return;
        dx /= length; dy /= length; dz /= length;
        double body = size * 0.34, wide = size * 0.07;
        double tx = now[0] - dx * body, ty = now[1] - dy * body, tz = now[2] - dz * body;
        double flicker = 0.8 + 0.2 * Math.sin(time * 31);
        q.beam(tx - dx * body * 1.3 * flicker, ty - dy * body * 1.3 * flicker, tz - dz * body * 1.3 * flicker, tx, ty, tz,
                0, wide * 0.9, argb(0xFF5A1F, 0), argb(0xFFD35A, 0.95));
        q.glow(tx, ty, tz, wide * 2.4, argb(0xFF9A2F, 0.55));
        // Fins, hull, nose and window.
        q.beam(tx - dx * wide, ty - dy * wide, tz - dz * wide, tx + dx * body * 0.3, ty + dy * body * 0.3, tz + dz * body * 0.3,
                wide * 2.1, wide * 0.8, argb(0xE2433B, 1), argb(0xE2433B, 1));
        q.beam(tx, ty, tz, now[0], now[1], now[2], wide, wide, argb(0xEDEFF5, 1), argb(0xEDEFF5, 1));
        q.beam(now[0], now[1], now[2], now[0] + dx * body * 0.42, now[1] + dy * body * 0.42, now[2] + dz * body * 0.42,
                wide, 0, argb(0xE2433B, 1), argb(0xE2433B, 1));
        q.glow(now[0] - dx * body * 0.3, now[1] - dy * body * 0.3, now[2] - dz * body * 0.3, wide * 0.75, argb(0x59C8FF, 1));
    }

    private double[] orbit(double mx, double my, double mz, double size, double a) {
        return q.onFace(mx, my, mz, Math.cos(a) * size * 1.65, Math.sin(a) * size * 0.8);
    }

    private double[] launch(double mx, double my, double mz, double size, double t) {
        double eased = t * t * (3 - 2 * t);
        return q.onFace(mx, my, mz, -size * 3.2 * (1 - eased), -size * 5 * (1 - eased) + size * 1.15 * eased);
    }

    /** Short beams from your own eyes, shown only when the camera is outside your head. */
    void lasers(WorldView v, double seconds) {
        view = v; time = seconds;
        if (!lasers.enabled || !view.bodyVisible) return;
        if (view.cameraX * view.cameraX + view.cameraY * view.cameraY + view.cameraZ * view.cameraZ < 1) return;
        double yaw = Math.toRadians(view.yaw), pitch = Math.toRadians(view.pitch);
        double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        int color = lasers.color("color", nx.prefs.accentColor()) & 0xFFFFFF;
        double reach = lasers.num("length"), pulse = 0.85 + 0.15 * Math.sin(time * 19);
        for (int side = -1; side <= 1; side += 2) {
            double x = fx * 0.27 + rx * 0.12 * side, y = fy * 0.27 + 0.02, z = fz * 0.27 + rz * 0.12 * side;
            q.streak(x, y, z, x + fx * reach, y + fy * reach, z + fz * reach, 0.02 * pulse, color, 0.95, 0);
            q.glow(x, y, z, 0.11 * pulse, argb(color, 0.8));
            q.glow(x, y, z, 0.04, argb(mix(color, 0xFFFFFF, 0.7), clamp(pulse)));
        }
    }
}
