package dev.nexora.core.fx;

import static dev.nexora.core.fx.Quads.argb;
import static dev.nexora.core.fx.Quads.clamp;
import static dev.nexora.core.fx.Quads.mix;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;
import dev.nexora.core.fx.WorldEffects.Burst;
import dev.nexora.core.fx.WorldEffects.Point;
import java.util.List;

/** Smooth versions of the effects around your character and your targets. */
final class BodyEffects {
    private static final double TAU = Math.PI * 2;
    private final Nexora nx;
    private final WorldEffects effects;
    private final Quads q;
    private final Module trail, glow, blade, hit, kill, sword;
    private WorldView view;
    private double time;

    BodyEffects(Nexora nx, WorldEffects effects, Quads q) {
        this.nx = nx; this.effects = effects; this.q = q;
        trail = nx.modules.get("motion_trail"); glow = nx.modules.get("glow"); blade = nx.modules.get("blade");
        hit = nx.modules.get("hit_effects"); kill = nx.modules.get("kill_effect");
        sword = nx.modules.get("sword_fx");
    }

    void render(WorldView v, double seconds) {
        view = v; time = seconds;
        if (trail.enabled && v.bodyVisible) trail();
        if (glow.enabled && v.bodyVisible) aura();
        for (Burst b : effects.bursts()) {
            double t = clamp((b.age + v.partial) / b.life);
            if (b.kind == Burst.SWING) { if (blade.enabled && v.bodyVisible) swing(b, t); }
            else if (b.kind == Burst.HIT) { if (hit.enabled) hit(b, t); }
            else if (b.kind == Burst.KILL) { if (kill.enabled) kill(b, t); }
            else if (sword.enabled) sword(b, t);
        }
    }

    private int rgb(Module m) { return m.color("color", nx.prefs.accentColor()) & 0xFFFFFF; }

    // ---------------------------------------------------------------- motion trail

    private void trail() {
        List<Point> points = effects.trail();
        // The newest point is this tick's position, which the rendered body has not reached yet.
        int last = points.size() - 1;
        if (last < 1) return;
        int color = rgb(trail);
        double size = trail.num("size");
        boolean lines = trail.pick("style").equals("Lines");
        double headX = 0, headY = view.feetY - view.y, headZ = 0;
        for (int i = 0; i < last; i++) {
            Point a = points.get(i);
            double ax = a.x - view.x, ay = a.y - view.y, az = a.z - view.z;
            double bx = headX, by = headY, bz = headZ, fb = 1;
            if (i + 1 < last) {
                Point b = points.get(i + 1);
                bx = b.x - view.x; by = b.y - view.y; bz = b.z - view.z;
                fb = life(b);
            }
            double fa = life(a);
            double na = fa * q.near(ax, ay + 0.8, az), nb = fb * q.near(bx, by + 0.8, bz);
            if (lines) {
                for (int line = 0; line < 2; line++) {
                    double h = line == 0 ? 0.2 : 1.15;
                    q.streak(ax, ay + h, az, bx, by + h, bz, 0.018 * size, color, na * 0.85, nb * 0.85);
                }
            } else {
                double low = 0.15, mid = low + 0.4 * size, high = low + 0.9 * size;
                wall(ax, ay + low, az, bx, by + low, bz, ax, ay + mid, az, bx, by + mid, bz,
                        argb(color, 0), argb(color, 0), argb(color, nb * 0.6), argb(color, na * 0.6));
                wall(ax, ay + mid, az, bx, by + mid, bz, ax, ay + high, az, bx, by + high, bz,
                        argb(color, na * 0.6), argb(color, nb * 0.6), argb(color, 0), argb(color, 0));
                q.beam(ax, ay + mid, az, bx, by + mid, bz, 0.012, 0.012,
                        argb(mix(color, 0xFFFFFF, 0.5), na), argb(mix(color, 0xFFFFFF, 0.5), nb));
            }
        }
    }

    private double life(Point p) {
        double f = clamp(1 - (p.age + view.partial - 1) / WorldEffects.TRAIL_LIFE);
        return f * f;
    }

    private void wall(double ax, double ay, double az, double bx, double by, double bz,
                      double cx, double cy, double cz, double dx, double dy, double dz, int c0, int c1, int c2, int c3) {
        q.corner(ax, ay, az, c0); q.corner(bx, by, bz, c1); q.corner(dx, dy, dz, c2); q.corner(cx, cy, cz, c3);
    }

    // ---------------------------------------------------------------- aura

    private void aura() {
        int color = rgb(glow);
        int count = (int) glow.num("density");
        double radius = glow.num("radius"), feet = view.feetY - view.y;
        String style = glow.pick("style");
        if (style.equals("Rings")) {
            int rings = 1 + count / 3;
            for (int i = 0; i < rings; i++) {
                double y = feet + 0.1 + 1.6 * (0.5 + 0.5 * Math.sin(time * 1.5 + i * TAU / rings / 2));
                q.ring(0, y, 0, radius, 0.06, 0, TAU, color, 0.75 * q.near(radius, y, 0));
            }
        } else if (style.equals("Helix")) {
            int strands = 1 + count / 4, segments = 30;
            for (int s = 0; s < strands; s++) {
                double px = 0, py = 0, pz = 0, pa = 0;
                for (int i = 0; i <= segments; i++) {
                    double t = i / (double) segments, a = time * 2.2 + t * TAU * 1.3 + s * TAU / strands;
                    double x = Math.cos(a) * radius, y = feet + t * 1.9, z = Math.sin(a) * radius;
                    double alpha = Math.sin(Math.PI * t) * 0.9 * q.near(x, y, z);
                    if (i > 0) q.streak(px, py, pz, x, y, z, 0.014, color, pa, alpha);
                    px = x; py = y; pz = z; pa = alpha;
                }
            }
        } else {
            for (int i = 0; i < count; i++) {
                double px = 0, py = 0, pz = 0;
                // The tail is the orb's own recent path, so it curves with the orbit.
                for (int k = 0; k <= 9; k++) {
                    double then = time - k * 0.035;
                    double a = then * 2.1 + i * TAU / count;
                    double x = Math.cos(a) * radius, z = Math.sin(a) * radius;
                    double y = feet + 0.25 + 1.4 * (0.5 + 0.5 * Math.sin(then * 1.7 + i * 2.1));
                    double fade = (1 - k / 10.0) * q.near(x, y, z);
                    if (k == 0) {
                        q.glow(x, y, z, 0.16, argb(color, 0.55 * fade));
                        q.glow(x, y, z, 0.05, argb(mix(color, 0xFFFFFF, 0.7), fade));
                    } else {
                        q.beam(px, py, pz, x, y, z, 0.03 * (1 - (k - 1) / 10.0), 0.03 * (1 - k / 10.0),
                                argb(color, 0.7 * fade), argb(color, 0.7 * fade * 0.85));
                    }
                    px = x; py = y; pz = z;
                }
            }
        }
    }

    // ---------------------------------------------------------------- sword swing

    private void swing(Burst b, double t) {
        int color = rgb(blade);
        double size = blade.num("size"), yaw = Math.toRadians(b.yaw);
        double eased = 1 - (1 - t) * (1 - t);
        double head = eased * 1.25, tail = Math.max(0, head - 0.65), fade = 1 - t * t * t;
        int segments = 24;
        double[] previous = null;
        for (int i = 0; i <= segments; i++) {
            double s = Math.min(1, tail + (Math.min(1, head) - tail) * i / segments);
            double strength = clamp((s - tail) / 0.65);
            double angle = yaw + Math.toRadians(-62 + s * 124);
            double dx = -Math.sin(angle), dz = Math.cos(angle);
            double y = -0.12 - s * 0.55;
            double thick = 0.2 * size * Math.sin(Math.PI * clamp(strength * 0.92 + 0.04));
            double[] now = {dx * (1.65 - thick), y, dz * (1.65 - thick), dx * 1.65, y, dz * 1.65, strength * fade};
            if (previous != null) {
                q.corner(previous[0], previous[1], previous[2], argb(color, 0));
                q.corner(now[0], now[1], now[2], argb(color, 0));
                q.corner(now[3], now[4], now[5], argb(color, now[6] * 0.75));
                q.corner(previous[3], previous[4], previous[5], argb(color, previous[6] * 0.75));
                q.beam(previous[3], previous[4], previous[5], now[3], now[4], now[5], 0.012, 0.012,
                        argb(mix(color, 0xFFFFFF, 0.65), previous[6]), argb(mix(color, 0xFFFFFF, 0.65), now[6]));
            }
            previous = now;
        }
        if (blade.pick("style").equals("Sparks")) {
            for (int i = 0; i < 14; i++) {
                double s = hash(b.seed, i);
                if (s > head) continue;
                double angle = yaw + Math.toRadians(-62 + s * 124);
                double reach = 1.65 + t * (0.25 + 0.6 * hash(b.seed, i + 40));
                double y = -0.12 - s * 0.55 + (hash(b.seed, i + 80) - 0.5) * 0.5 * t - 0.4 * t * t;
                double dx = -Math.sin(angle), dz = Math.cos(angle);
                q.streak(dx * (reach - 0.12), y, dz * (reach - 0.12), dx * reach, y, dz * reach, 0.008 * size,
                        color, 0, fade);
            }
        }
    }

    // ---------------------------------------------------------------- replacements for the game's sword particles

    private void sword(Burst b, double t) {
        double size = sword.num("size"), x = b.x - view.x, y = b.y - view.y, z = b.z - view.z;
        // Axes of a flat picture at the effect that faces the camera.
        double fx = x - view.cameraX, fy = y - view.cameraY, fz = z - view.cameraZ;
        double flat = Math.sqrt(fx * fx + fz * fz), length = Math.sqrt(flat * flat + fy * fy);
        if (length < 0.05) return;
        double rx = flat < 1e-4 ? 1 : -fz / flat, rz = flat < 1e-4 ? 0 : fx / flat;
        double ux = -rz * fy / length, uy = (rz * fx - rx * fz) / length, uz = rx * fy / length;
        double[] axes = {x, y, z, rx, rz, ux, uy, uz};
        double fade = (1 - t * t) * q.near(x, y, z), out = 1 - (1 - t) * (1 - t) * (1 - t);

        if (b.kind == Burst.CRIT) {
            int color = sword.color("critColor", nx.prefs.accentColor()) & 0xFFFFFF, white = mix(color, 0xFFFFFF, 0.75);
            double turn = (hash(b.seed, 1) - 0.5) * 0.6;
            // Two crossed cuts with sharp ends.
            for (int i = 0; i < 2; i++) {
                double a = turn + (i == 0 ? 0.75 : TAU / 2 - 0.75);
                double reach = (0.35 + 0.65 * out) * size, thick = 0.075 * size * (1 - t);
                flatStreak(axes, a, -reach, 0, 0, thick, color, 0, fade);
                flatStreak(axes, a, 0, reach, thick, 0, color, fade, 0);
                flatStreak(axes, a, -reach * 0.7, 0, 0, thick * 0.35, white, 0, fade);
                flatStreak(axes, a, 0, reach * 0.7, thick * 0.35, 0, white, fade, 0);
            }
            q.glow(x, y, z, 0.35 * size, argb(color, fade * (1 - t) * 0.7));
            for (int i = 0; i < 8; i++) {
                double a = i * TAU / 8 + hash(b.seed, i + 5) * 0.5;
                double far = (0.25 + (0.7 + 0.35 * hash(b.seed, i + 20)) * out) * size;
                flatStreak(axes, a, far - 0.2 * size * (1 - t * 0.6), far, 0, 0.022 * size, white, 0, fade);
            }
        } else if (b.kind == Burst.ENCHANT) {
            int color = sword.color("enchantColor", nx.prefs.accentColor()) & 0xFFFFFF, white = mix(color, 0xFFFFFF, 0.7);
            // Small lightning forks that jump outwards and re-shape every tick.
            int flicker = b.seed * 31 + b.age;
            for (int fork = 0; fork < 6; fork++) {
                double a = fork * TAU / 6 + hash(b.seed, fork) * 0.8;
                double start = 0.12 * size + 0.3 * size * out;
                double px = Math.cos(a) * start, py = Math.sin(a) * start;
                for (int step = 1; step <= 4; step++) {
                    double r = start + step * 0.2 * size * (0.5 + 0.5 * out);
                    double bend = a + (step % 2 == 0 ? 1 : -1) * (0.08 + 0.2 * hash(flicker, fork * 7 + step));
                    double nx1 = Math.cos(bend) * r, ny1 = Math.sin(bend) * r;
                    double w0 = 1 - (step - 1) / 4.0, w1 = 1 - step / 4.0;
                    segment(axes, px, py, nx1, ny1, 0.034 * size * w0, 0.034 * size * w1, color, fade * 0.9, fade * 0.9);
                    segment(axes, px, py, nx1, ny1, 0.011 * size * w0, 0.011 * size * w1, white, fade, fade);
                    px = nx1; py = ny1;
                }
            }
            q.halo(x, y, z, (0.18 + 0.55 * out) * size, 0.07 * size, argb(color, fade * 0.7));
        } else {
            int color = sword.color("sweepColor", nx.prefs.accentColor()) & 0xFFFFFF, white = mix(color, 0xFFFFFF, 0.75);
            // One wide crescent that sweeps from right to left.
            double head = 1 - (1 - t) * (1 - t), tail = Math.max(0, t * 1.3 - 0.3);
            int segments = 28;
            for (int i = 0; i < segments; i++) {
                double s0 = tail + (head - tail) * i / segments, s1 = tail + (head - tail) * (i + 1) / segments;
                double[] p0 = crescent(s0, size), p1 = crescent(s1, size);
                // Both ends of the visible part taper to a point, thickest towards the leading end.
                double w0 = blade(i / (double) segments), w1 = blade((i + 1) / (double) segments);
                double a0 = fade * (0.2 + 0.8 * (i / (double) segments)), a1 = fade * (0.2 + 0.8 * ((i + 1) / (double) segments));
                segment(axes, p0[0], p0[1], p1[0], p1[1], 0.17 * size * w0, 0.17 * size * w1, color, a0 * 0.55, a1 * 0.55);
                segment(axes, p0[0], p0[1], p1[0], p1[1], 0.035 * size * w0, 0.035 * size * w1, white, a0, a1);
            }
        }
    }

    private static double blade(double along) { return Math.sin(Math.PI * Math.pow(along, 1.6)); }

    private static double[] crescent(double s, double size) {
        double a = -0.25 + s * (Math.PI + 0.5);
        return new double[]{Math.cos(a) * 1.05 * size, -Math.sin(a) * 0.58 * size + 0.25 * size};
    }

    /** A straight piece of the flat picture along one angle, between two distances from the centre. */
    private void flatStreak(double[] axes, double angle, double from, double to, double halfFrom, double halfTo,
                            int color, double alphaFrom, double alphaTo) {
        double c = Math.cos(angle), s = Math.sin(angle);
        segment(axes, c * from, s * from, c * to, s * to, halfFrom, halfTo, color, alphaFrom, alphaTo);
    }

    private void segment(double[] o, double x1, double y1, double x2, double y2, double half1, double half2,
                         int color, double alpha1, double alpha2) {
        q.beam(o[0] + o[3] * x1 + o[5] * y1, o[1] + o[6] * y1, o[2] + o[4] * x1 + o[7] * y1,
                o[0] + o[3] * x2 + o[5] * y2, o[1] + o[6] * y2, o[2] + o[4] * x2 + o[7] * y2,
                half1, half2, argb(color, alpha1), argb(color, alpha2));
    }

    // ---------------------------------------------------------------- hit

    private void hit(Burst b, double t) {
        int color = rgb(hit);
        double size = hit.num("size"), x = b.x - view.x, y = b.y - view.y, z = b.z - view.z;
        double fade = (1 - t * t) * q.near(x, y, z), out = 1 - (1 - t) * (1 - t) * (1 - t);
        int amount = (int) hit.num("amount");
        String style = hit.pick("style");
        if (style.equals("Ring")) {
            q.halo(x, y, z, 0.15 + out * 0.75 * size, 0.1 * size, argb(color, fade));
            if (t > 0.18) q.halo(x, y, z, 0.15 + (out - 0.18) * 0.55 * size, 0.06 * size, argb(color, fade * 0.7));
        } else if (style.equals("Spiral")) {
            for (int strand = 0; strand < 2; strand++) {
                double px = 0, py = 0, pz = 0, pa = 0;
                for (int i = 0; i <= amount; i++) {
                    double s = i / (double) amount, a = s * TAU * 1.5 + strand * Math.PI + t * 4;
                    double r = 0.35 + 0.35 * out;
                    double cx = x + Math.cos(a) * r, cy = y - 0.7 + 1.4 * s * Math.min(1, out * 1.4), cz = z + Math.sin(a) * r;
                    double alpha = fade * (0.2 + 0.8 * s);
                    if (i > 0) q.streak(px, py, pz, cx, cy, cz, 0.018 * size, color, pa, alpha);
                    px = cx; py = cy; pz = cz; pa = alpha;
                }
            }
        } else {
            q.glow(x, y, z, 0.3 * size * (1 + out), argb(color, fade * (1 - t) * 0.7));
            shards(b, x, y, z, amount, 1.15 * size, 0.018 * size, color, out, fade, 0.35 * t * t);
        }
    }

    /** Streaks flying outwards from a point, spread evenly with a little variation. */
    private void shards(Burst b, double x, double y, double z, int amount, double reach, double half, int color,
                        double out, double fade, double drop) {
        for (int i = 0; i < amount; i++) {
            double yy = 1 - 2 * (i + 0.5) / amount, flat = Math.sqrt(1 - yy * yy), a = i * 2.399963 + b.seed;
            double dx = Math.cos(a) * flat, dz = Math.sin(a) * flat;
            double far = reach * out * (0.55 + 0.45 * hash(b.seed, i));
            double close = Math.max(0, far - reach * 0.28 * (1 - out * 0.7));
            q.streak(x + dx * close, y + yy * close - drop, z + dz * close,
                    x + dx * far, y + yy * far - drop, z + dz * far, half, color, 0, fade);
        }
    }

    // ---------------------------------------------------------------- elimination

    private void kill(Burst b, double t) {
        int color = rgb(kill);
        double size = kill.num("size"), x = b.x - view.x, y = b.y - view.y, z = b.z - view.z;
        double fade = 1 - t * t, out = 1 - Math.pow(1 - t, 3);
        String style = kill.pick("style");
        q.ring(x, y + 0.08, z, 0.3 + out * 2.2 * size, 0.16, 0, TAU, color, fade);
        if (style.equals("Pillar")) {
            double height = (0.5 + 5.5 * out) * size;
            for (int layer = 0; layer < 2; layer++) {
                double r = (layer == 0 ? 0.5 : 0.18) * size * (1 - 0.5 * t);
                int c = layer == 0 ? color : mix(color, 0xFFFFFF, 0.6);
                double alpha = fade * (layer == 0 ? 0.4 : 0.75);
                for (int i = 0; i < 20; i++) {
                    double a = i * TAU / 20, a2 = (i + 1) * TAU / 20;
                    q.corner(x + Math.cos(a) * r, y, z + Math.sin(a) * r, argb(c, alpha));
                    q.corner(x + Math.cos(a2) * r, y, z + Math.sin(a2) * r, argb(c, alpha));
                    q.corner(x + Math.cos(a2) * r, y + height, z + Math.sin(a2) * r, argb(c, 0));
                    q.corner(x + Math.cos(a) * r, y + height, z + Math.sin(a) * r, argb(c, 0));
                }
            }
            for (int i = 0; i < 3; i++) {
                double h = (t * 1.6 + i / 3.0) % 1;
                q.ring(x, y + h * height * 0.7, z, 0.7 * size * (1 - h * 0.5), 0.05, 0, TAU, color, fade * (1 - h));
            }
        } else if (style.equals("Nova")) {
            q.glow(x, y + 1, z, 1.1 * size * (0.4 + out), argb(color, fade * (1 - t) * 0.8));
            q.halo(x, y + 1, z, 0.2 + out * 1.9 * size, 0.18, argb(color, fade));
            shards(b, x, y + 1, z, 48, 2.4 * size, 0.022 * size, color, out, fade, 0.5 * t * t);
        } else {
            q.glow(x, y + 0.9, z, 0.9 * size, argb(0xFFD167, (1 - t) * (1 - t) * 0.7));
        }
    }

    static double hash(int i, int salt) {
        double v = Math.sin(i * 127.1 + salt * 311.7) * 43758.5453;
        return v - Math.floor(v);
    }
}
