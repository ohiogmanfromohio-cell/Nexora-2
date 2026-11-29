package dev.nexora.core.fx;

import static dev.nexora.core.fx.Quads.argb;
import static dev.nexora.core.fx.Quads.clamp;
import static dev.nexora.core.fx.Quads.mix;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;
import dev.nexora.core.fx.WorldEffects.Burst;

/**
 * Spinning 3D coins stamped with the Bitcoin or Litecoin currency sign. They orbit your character,
 * and can also fountain out of an eliminated target.
 */
final class Coins {
    private static final double TAU = Math.PI * 2;
    private static final int SIDES = 24;

    /** {face, rim, edge, symbol} */
    private static final int[] GOLD = {0xE8A023, 0xFFD36A, 0xA96F0F, 0xFFF4D2};
    private static final int[] SILVER = {0x8EA6C2, 0xDCE7F3, 0x5F7590, 0xFFFFFF};

    /** Strokes {x1, y1, x2, y2} of the Bitcoin sign, in a box about one unit tall. */
    private static final double[][] BITCOIN = {
        {-0.19, -0.42, -0.19, 0.42}, {-0.32, 0.42, 0.08, 0.42}, {-0.19, 0.01, 0.1, 0.01}, {-0.32, -0.42, 0.12, -0.42},
        {0.08, 0.42, 0.23, 0.31}, {0.23, 0.31, 0.23, 0.13}, {0.23, 0.13, 0.08, 0.01},
        {0.1, 0.01, 0.28, -0.12}, {0.28, -0.12, 0.28, -0.31}, {0.28, -0.31, 0.12, -0.42},
        {-0.09, 0.42, -0.09, 0.6}, {0.07, 0.42, 0.07, 0.6}, {-0.09, -0.42, -0.09, -0.6}, {0.07, -0.42, 0.07, -0.6},
    };
    /** The letter L with a stroke through it. */
    private static final double[][] LITECOIN = {
        {-0.12, 0.5, -0.12, -0.42}, {-0.12, -0.42, 0.3, -0.42}, {-0.33, -0.07, 0.17, 0.17},
    };

    private final Nexora nx;
    private final WorldEffects effects;
    private final Quads q;
    private final Module orbit, kill;
    private WorldView view;
    private double time;

    Coins(Nexora nx, WorldEffects effects, Quads q) {
        this.nx = nx; this.effects = effects; this.q = q;
        orbit = nx.modules.get("coins"); kill = nx.modules.get("kill_effect");
    }

    private boolean showering() {
        if (!kill.enabled || !kill.pick("style").equals("Coin Shower")) return false;
        for (Burst b : effects.bursts()) if (b.kind == Burst.KILL) return true;
        return false;
    }

    boolean hasWork() { return orbit.enabled || showering(); }

    /** The coins themselves; drawn on the solid layer. */
    void solid(WorldView v, double seconds) { view = v; time = seconds; each(false); }

    /** The soft light around each coin; drawn on the translucent layer. */
    void light(WorldView v, double seconds) { view = v; time = seconds; each(true); }

    private void each(boolean light) {
        if (orbit.enabled && view.bodyVisible) orbiting(light);
        if (showering()) for (Burst b : effects.bursts()) if (b.kind == Burst.KILL) shower(b, light);
    }

    private void orbiting(boolean light) {
        String type = orbit.pick("coin");
        int count = (int) orbit.num("amount");
        double radius = orbit.num("radius"), size = orbit.num("size"), speed = orbit.num("speed");
        double base = view.feetY - view.y + orbit.num("height");
        for (int i = 0; i < count; i++) {
            double a = time * speed * 0.7 + i * TAU / count;
            double x = Math.cos(a) * radius, z = Math.sin(a) * radius;
            double y = base + 0.16 * Math.sin(time * 1.7 + i * 1.9);
            // Solid coins cannot fade, so they shrink away instead of blocking the view.
            double scale = q.near(x, y, z);
            boolean bitcoin = type.equals("Bitcoin") || (type.equals("Mixed") && i % 2 == 0);
            put(x, y, z, size * scale, time * speed * 2.2 + i * 1.3, bitcoin, light);
        }
    }

    private void shower(Burst b, boolean light) {
        double age = (b.age + view.partial) / 20.0, t = clamp((b.age + view.partial) / b.life);
        double size = kill.num("size");
        double shrink = clamp((1 - t) * 4) * clamp(t * 12);
        for (int i = 0; i < 16; i++) {
            double a = i * 2.399963, out = (0.7 + 1.5 * BodyEffects.hash(b.seed, i)) * size;
            double up = 3.4 + 2.4 * BodyEffects.hash(b.seed, i + 30);
            double x = b.x - view.x + Math.cos(a) * out * age;
            double z = b.z - view.z + Math.sin(a) * out * age;
            double y = b.y - view.y + 0.9 + up * age - 4.6 * age * age;
            put(x, Math.max(b.y - view.y + 0.1, y), z, 0.15 * size * shrink * q.near(x, y, z), age * 11 + i, i % 2 == 0, light);
        }
    }

    private void put(double x, double y, double z, double radius, double spin, boolean bitcoin, boolean light) {
        if (radius < 0.005) return;
        int[] tones = bitcoin ? GOLD : SILVER;
        if (light) q.glow(x, y, z, radius * 2.1, argb(tones[1], 0.16));
        else coin(x, y, z, radius, spin, tones, bitcoin ? BITCOIN : LITECOIN);
    }

    private void coin(double x, double y, double z, double radius, double spin, int[] tones, double[][] sign) {
        // Right and normal vectors of a coin standing upright and turning about the vertical axis.
        double rx = Math.cos(spin), rz = Math.sin(spin), nx0 = -rz, nz0 = rx;
        double half = radius * 0.11;
        double side = (q.camX - x) * nx0 + (q.camZ - z) * nz0 >= 0 ? 1 : -1;

        for (int i = 0; i < SIDES; i++) {
            double a = i * TAU / SIDES, b = (i + 1) * TAU / SIDES, m = (a + b) / 2;
            double ox = Math.cos(m) * rx, oy = Math.sin(m), oz = Math.cos(m) * rz;
            if ((q.camX - x - ox * radius) * ox + (q.camY - y - oy * radius) * oy + (q.camZ - z - oz * radius) * oz <= 0) continue;
            // Alternating tones give the edge its milled look.
            int c = solidColor(mix(tones[2], tones[1], (i % 2) * 0.35 + 0.15 * (1 + oy) / 2));
            point(x, y, z, rx, rz, nx0, nz0, radius, a, half, c);
            point(x, y, z, rx, rz, nx0, nz0, radius, b, half, c);
            point(x, y, z, rx, rz, nx0, nz0, radius, b, -half, c);
            point(x, y, z, rx, rz, nx0, nz0, radius, a, -half, c);
        }

        double shine = 0.5 + 0.5 * Math.sin(spin * 2);
        double front = side * half;
        for (int i = 0; i < SIDES; i++) {
            double a = i * TAU / SIDES, b = (i + 1) * TAU / SIDES, m = (a + b) / 2;
            double lit = 0.5 + 0.5 * Math.cos(m - 2.2);
            int face = solidColor(mix(tones[0], tones[1], lit * 0.35 * (0.5 + shine)));
            int rim = solidColor(mix(tones[2], tones[1], 0.45 + 0.55 * lit));
            point(x, y, z, rx, rz, nx0, nz0, 0, a, front, face);
            point(x, y, z, rx, rz, nx0, nz0, 0, b, front, face);
            point(x, y, z, rx, rz, nx0, nz0, radius * 0.8, b, front, face);
            point(x, y, z, rx, rz, nx0, nz0, radius * 0.8, a, front, face);
            point(x, y, z, rx, rz, nx0, nz0, radius * 0.8, a, front, rim);
            point(x, y, z, rx, rz, nx0, nz0, radius * 0.8, b, front, rim);
            point(x, y, z, rx, rz, nx0, nz0, radius, b, front, rim);
            point(x, y, z, rx, rz, nx0, nz0, radius, a, front, rim);
        }

        // The sign sits just proud of the face, mirrored on the back so it always reads correctly.
        double lift = side * (half + radius * 0.045), width = 0.065, scale = radius * 1.02;
        int ink = solidColor(tones[3]);
        for (double[] s : sign) {
            double dx = s[2] - s[0], dy = s[3] - s[1], len = Math.sqrt(dx * dx + dy * dy);
            double ex = dx / len * width * 0.7, ey = dy / len * width * 0.7;
            double px = -dy / len * width, py = dx / len * width;
            mark(x, y, z, rx, rz, nx0, nz0, (s[0] - ex + px) * side * scale, (s[1] - ey + py) * scale, lift, ink);
            mark(x, y, z, rx, rz, nx0, nz0, (s[2] + ex + px) * side * scale, (s[3] + ey + py) * scale, lift, ink);
            mark(x, y, z, rx, rz, nx0, nz0, (s[2] + ex - px) * side * scale, (s[3] + ey - py) * scale, lift, ink);
            mark(x, y, z, rx, rz, nx0, nz0, (s[0] - ex - px) * side * scale, (s[1] - ey - py) * scale, lift, ink);
        }
    }

    private static int solidColor(int rgb) { return 0xFF000000 | rgb; }

    private void point(double x, double y, double z, double rx, double rz, double nx0, double nz0,
                       double radius, double angle, double depth, int color) {
        mark(x, y, z, rx, rz, nx0, nz0, Math.cos(angle) * radius, Math.sin(angle) * radius, depth, color);
    }

    private void mark(double x, double y, double z, double rx, double rz, double nx0, double nz0,
                      double across, double up, double depth, int color) {
        q.corner(x + rx * across + nx0 * depth, y + up, z + rz * across + nz0 * depth, color);
    }
}
