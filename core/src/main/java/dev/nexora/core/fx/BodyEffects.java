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
    private final Module trail, glow, blade, hit, kill, sword, wings;
    private final ImpactArt impact;
    private WorldView view;
    private double time;

    BodyEffects(Nexora nx, WorldEffects effects, Quads q) {
        this.nx = nx; this.effects = effects; this.q = q;
        trail = nx.modules.get("motion_trail"); glow = nx.modules.get("glow"); blade = nx.modules.get("blade");
        hit = nx.modules.get("hit_effects"); kill = nx.modules.get("kill_effect");
        sword = nx.modules.get("sword_fx"); wings = nx.modules.get("wings");
        impact = new ImpactArt(nx, q);
    }

    void render(WorldView v, double seconds) {
        view = v; time = seconds;
        if (trail.enabled && v.bodyVisible) trail();
        if (wings.enabled && wingsVisible()) wings();
        if (glow.enabled && v.bodyVisible) aura();
        for (Burst b : effects.bursts()) {
            double t = clamp((b.age + v.partial) / b.life);
            if (b.kind == Burst.SWING) { if (blade.enabled && v.bodyVisible) swing(b, t); }
            else if (b.kind == Burst.HIT) { if (hit.enabled) impact.hit(v, hit, b, t); }
            else if (b.kind == Burst.KILL) { if (kill.enabled) impact.kill(v, kill, b, t); }
            else if (b.kind <= Burst.SWEEP && sword.enabled) sword(b, t);
        }
    }

    private int rgb(Module m) { return m.color("color", nx.prefs.accentColor()) & 0xFFFFFF; }

    /** The second colour when Two colors is on, otherwise the first. */
    private int rgb2(Module m) {
        return m.on("two_tone") ? m.color("color2", nx.prefs.accentColor()) & 0xFFFFFF : rgb(m);
    }

    // ---------------------------------------------------------------- motion trail

    private void trail() {
        List<Point> points = effects.trail();
        // The newest point is this tick's position, which the rendered body has not reached yet.
        int last = points.size() - 1;
        if (last < 1) return;
        int color = rgb(trail);
        double size = trail.num("size");
        int tail = rgb2(trail);
        String style = trail.pick("style");
        if (style.equals("Sparkles") || style.equals("Stars")) {
            scattered(points, color, tail, size, style.equals("Stars"));
            return;
        }
        boolean lines = style.equals("Lines"), helix = style.equals("Helix");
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
            // The colour shifts from the second towards the first as you get closer to the player.
            int shade = mix(tail, color, fa);
            if (lines) {
                for (int line = 0; line < 2; line++) {
                    double h = line == 0 ? 0.2 : 1.15;
                    q.streak(ax, ay + h, az, bx, by + h, bz, 0.018 * size, shade, na * 0.85, nb * 0.85);
                }
            } else if (helix) {
                for (int piece = 0; piece < 3; piece++) {
                    double s0 = piece / 3.0, s1 = (piece + 1) / 3.0;
                    for (int strand = 0; strand < 2; strand++) {
                        // Wound by tick, so the twist stays put in the world instead of sliding along.
                        double w0 = (i + s0) * 0.9 + strand * Math.PI + time * 2,
                                w1 = (i + s1) * 0.9 + strand * Math.PI + time * 2, r = 0.32 * size;
                        q.streak(ax + (bx - ax) * s0 + Math.cos(w0) * r, ay + (by - ay) * s0 + 0.75 + Math.sin(w0) * r,
                                az + (bz - az) * s0 + Math.sin(w0) * r * 0.5,
                                ax + (bx - ax) * s1 + Math.cos(w1) * r, ay + (by - ay) * s1 + 0.75 + Math.sin(w1) * r,
                                az + (bz - az) * s1 + Math.sin(w1) * r * 0.5, 0.028 * size,
                                strand == 0 ? color : tail, na * 0.9, nb * 0.9);
                    }
                }
            } else {
                double low = 0.15, mid = low + 0.4 * size, high = low + 0.9 * size;
                wall(ax, ay + low, az, bx, by + low, bz, ax, ay + mid, az, bx, by + mid, bz,
                        argb(shade, 0), argb(shade, 0), argb(shade, nb * 0.6), argb(shade, na * 0.6));
                wall(ax, ay + mid, az, bx, by + mid, bz, ax, ay + high, az, bx, by + high, bz,
                        argb(shade, na * 0.6), argb(shade, nb * 0.6), argb(shade, 0), argb(shade, 0));
                q.beam(ax, ay + mid, az, bx, by + mid, bz, 0.012, 0.012,
                        argb(mix(shade, 0xFFFFFF, 0.5), na), argb(mix(shade, 0xFFFFFF, 0.5), nb));
            }
        }
    }

    /** Little glints or stars left floating along the path. */
    private void scattered(List<Point> points, int color, int tail, double size, boolean stars) {
        for (int i = 0; i + 1 < points.size(); i++) {
            Point a = points.get(i);
            double f = life(a);
            // Each point of the path keeps its own pattern for as long as it lives.
            int seed = (int) (Math.floor(a.x * 31) * 7 + Math.floor(a.z * 31) * 13);
            for (int k = 0; k < (stars ? 2 : 5); k++) {
                double x = a.x - view.x + (hash(seed, k) - 0.5) * 0.7 * size;
                double y = a.y - view.y + 0.15 + hash(seed, k + 5) * 1.3 - (1 - f) * 0.35;
                double z = a.z - view.z + (hash(seed, k + 9) - 0.5) * 0.7 * size;
                double twinkle = 0.65 + 0.35 * Math.sin(time * 9 + seed + k * 2);
                double alpha = f * twinkle * q.near(x, y, z);
                if (alpha < 0.02) continue;
                int shade = mix(tail, color, f);
                if (stars) q.charm(x, y, z, Quads.STAR, 0.17 * size * (0.4 + 0.6 * f), seed + time * 2, shade, alpha);
                else {
                    q.glow(x, y, z, 0.13 * size, argb(shade, alpha * 0.5));
                    q.sparkle(x, y, z, 0.06 * size, argb(mix(shade, 0xFFFFFF, 0.5), alpha));
                }
            }
        }
    }

    private double life(Point p) {
        double f = clamp(1 - (p.age + view.partial - 1) / effects.trailLife());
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
        int second = rgb2(glow);
        if (style.equals("Halo")) {
            halo(color, second, radius);
        } else if (style.equals("Flames")) {
            flames(color, second, 24 + count * 7, radius, feet);
        } else if (style.equals("Hearts")) {
            for (int i = 0; i < count * 2 + 4; i++) {
                double up = (time * (0.16 + 0.08 * hash(i, 201)) + hash(i, 202)) % 1;
                double a = i * 2.399963 + time * 0.6, r = radius * (0.7 + 0.5 * hash(i, 203));
                double x = Math.cos(a) * r, y = feet + 0.1 + up * 2.1, z = Math.sin(a) * r;
                q.charm(x, y, z, Quads.HEART, 0.1 + 0.05 * hash(i, 204), 0.2 * Math.sin(time * 2 + i),
                        i % 2 == 0 ? color : second, Math.sin(Math.PI * up) * q.near(x, y, z));
            }
        } else if (style.equals("Galaxy")) {
            // A tilted disc of stardust with two arms.
            int dust = 60 + count * 22;
            for (int i = 0; i < dust; i++) {
                double s = hash(i, 211), r = radius * (0.45 + 1.1 * s);
                double a = (i % 2) * Math.PI + s * 3.4 + (hash(i, 212) - 0.5) * 0.9 + time * (1.3 - 0.6 * s);
                double x = Math.cos(a) * r, z = Math.sin(a) * r;
                double y = feet + 0.95 + x * 0.22 + (hash(i, 213) - 0.5) * 0.14;
                double alpha = (0.45 + 0.55 * Math.abs(Math.sin(time * 2 + i))) * q.near(x, y, z);
                q.sparkle(x, y, z, 0.024 + 0.04 * hash(i, 214) * hash(i, 215), argb(mix(color, second, s), alpha));
                if (i % 7 == 0) q.glow(x, y, z, 0.09, argb(mix(color, second, s), alpha * 0.35));
            }
        } else if (style.equals("Rings")) {
            int rings = 1 + count / 3;
            for (int i = 0; i < rings; i++) {
                double y = feet + 0.1 + 1.6 * (0.5 + 0.5 * Math.sin(time * 1.5 + i * TAU / rings / 2));
                q.ring(0, y, 0, radius, 0.06, 0, TAU, i % 2 == 0 ? color : second, 0.75 * q.near(radius, y, 0));
            }
        } else if (style.equals("Helix")) {
            int strands = 1 + count / 4, segments = 30;
            for (int s = 0; s < strands; s++) {
                double px = 0, py = 0, pz = 0, pa = 0;
                for (int i = 0; i <= segments; i++) {
                    double t = i / (double) segments, a = time * 2.2 + t * TAU * 1.3 + s * TAU / strands;
                    double x = Math.cos(a) * radius, y = feet + t * 1.9, z = Math.sin(a) * radius;
                    double alpha = Math.sin(Math.PI * t) * 0.9 * q.near(x, y, z);
                    if (i > 0) q.streak(px, py, pz, x, y, z, 0.014, s % 2 == 0 ? color : second, pa, alpha);
                    px = x; py = y; pz = z; pa = alpha;
                }
            }
        } else {
            for (int i = 0; i < count; i++) {
                int paint = i % 2 == 0 ? color : second;
                double px = 0, py = 0, pz = 0;
                // The tail is the orb's own recent path, so it curves with the orbit.
                for (int k = 0; k <= 9; k++) {
                    double then = time - k * 0.035;
                    double a = then * 2.1 + i * TAU / count;
                    double x = Math.cos(a) * radius, z = Math.sin(a) * radius;
                    double y = feet + 0.25 + 1.4 * (0.5 + 0.5 * Math.sin(then * 1.7 + i * 2.1));
                    double fade = (1 - k / 10.0) * q.near(x, y, z);
                    if (k == 0) {
                        q.glow(x, y, z, 0.16, argb(paint, 0.55 * fade));
                        q.glow(x, y, z, 0.05, argb(mix(paint, 0xFFFFFF, 0.7), fade));
                    } else {
                        q.beam(px, py, pz, x, y, z, 0.03 * (1 - (k - 1) / 10.0), 0.03 * (1 - k / 10.0),
                                argb(paint, 0.7 * fade), argb(paint, 0.7 * fade * 0.85));
                    }
                    px = x; py = y; pz = z;
                }
            }
        }
    }

    /** A floating ring of light above your head. */
    private void halo(int color, int second, double radius) {
        double y = 0.5 + 0.035 * Math.sin(time * 1.8), r = 0.2 + radius * 0.14;
        double alpha = q.near(r, y, 0);
        q.ring(0, y, 0, r, 0.035, 0, TAU, color, alpha);
        q.ring(0, y, 0, r * 1.07, 0.09, 0, TAU, color, alpha * 0.3);
        for (int i = 0; i < 40; i++) {
            double a = i * TAU / 40, b = (i + 1) * TAU / 40;
            q.beam(Math.cos(a) * r, y, Math.sin(a) * r, Math.cos(b) * r, y, Math.sin(b) * r, 0.014, 0.014,
                    argb(mix(color, 0xFFFFFF, 0.55), alpha), argb(mix(color, 0xFFFFFF, 0.55), alpha));
        }
        for (int i = 0; i < 4; i++) {
            double a = time * 1.4 + i * TAU / 4;
            q.glow(Math.cos(a) * r, y, Math.sin(a) * r, 0.07, argb(second, alpha * 0.9));
        }
    }

    /** Tongues of fire rising in a circle around your feet. */
    private void flames(int color, int second, int count, double radius, double feet) {
        for (int i = 0; i < count; i++) {
            double up = (time * (0.7 + 0.5 * hash(i, 221)) + hash(i, 222)) % 1;
            double a = i * 2.399963 + Math.sin(time * 1.3 + i) * 0.2, r = radius * (1 - 0.35 * up);
            double x = Math.cos(a) * r, z = Math.sin(a) * r, y = feet + 0.05 + up * (0.9 + 0.8 * hash(i, 223));
            double alpha = Math.sin(Math.PI * Math.min(1, up * 0.9 + 0.05)) * q.near(x, y, z);
            double wobble = Math.sin(time * 7 + i * 3) * 0.05;
            int paint = mix(color, second, up);
            q.glow(x, y, z, 0.22 * (1 - up * 0.6), argb(paint, alpha * 0.55));
            q.beam(x, y - 0.05, z, x + wobble, y + 0.34 * (1 - up * 0.5), z, 0.075 * (1 - up), 0,
                    argb(mix(paint, 0xFFFFFF, 0.45 * (1 - up)), alpha), argb(paint, 0));
        }
    }

    // ---------------------------------------------------------------- wings

    /** Only seen from outside your head, while you are upright or gliding (not swimming or asleep). */
    private boolean wingsVisible() {
        double cx = view.cameraX, cy = view.cameraY, cz = view.cameraZ;
        return view.bodyVisible && cx * cx + cy * cy + cz * cz > 1
                && (view.glide > 0 || view.y - view.feetY > 1.1);
    }

    /** Axes of the wing being drawn: across, up and out of the back, plus the side's sign. */
    private double wingRightX, wingRightZ, wingUpX, wingUpY, wingUpZ, wingBackX, wingBackY, wingBackZ;
    /** Where the wings join the body, relative to the eyes. */
    private double rootX, rootY, rootZ;
    private double wingSide, wingFold, wingSize;

    /** Builds the frame the wings hang from. Gliding tips the whole body forward around the feet. */
    private void wingFrame() {
        double turn = Math.toRadians(view.bodyYaw);
        wingRightX = -Math.cos(turn); wingRightZ = -Math.sin(turn);
        double backX = Math.sin(turn), backZ = -Math.cos(turn);
        // The same lean the game gives the player model while gliding.
        double lean = Math.toRadians(view.glide * (-90 - view.pitch));
        double c = Math.cos(lean), s = Math.sin(lean);
        wingUpX = s * backX; wingUpY = c; wingUpZ = s * backZ;
        wingBackX = c * backX; wingBackY = -s; wingBackZ = c * backZ;
        // Upright, the joint follows the eyes down when sneaking. Gliding moves the eyes, so use the usual height.
        double height = (view.glide > 0 ? 1.2 : view.y - view.feetY - 0.42) + wings.num("lift");
        rootX = wingUpX * height; rootY = view.feetY - view.y + wingUpY * height; rootZ = wingUpZ * height;
    }

    /** A wing's colour: the style's own until the player picks one. */
    private int wingColor(String id, int natural) {
        dev.nexora.core.Setting.Tint tint = (dev.nexora.core.Setting.Tint) wings.setting(id);
        return natural >= 0 && tint.untouched() ? natural : tint.resolve(nx.prefs.accentColor()) & 0xFFFFFF;
    }

    private void wings() {
        wingFrame();
        nx.wingsDrawn = true;
        wingSize = wings.num("size");
        String style = wings.pick("style");
        double speed = wings.num("speed");
        double rate = style.equals("Fairy") ? 7 : style.equals("Butterfly") ? 3.6 : 2.4;
        double reach = style.equals("Butterfly") ? 0.34 : style.equals("Mecha") || style.equals("Crystal") ? 0.1
                : style.equals("Fairy") ? 0.22 : 0.24;
        double beat = Math.sin(time * rate * speed) * reach;
        double standing = 0.9 - 0.8 * wings.num("spread") + beat;
        // In flight they open out and the beat calms down.
        wingFold = standing + (0.14 + beat * 0.3 - standing) * view.glide;
        int[] natural = natural(style);
        int color = wingColor("color", natural[0]), tip = wingColor("color2", natural[1]);
        double alpha = q.near(rootX + wingBackX * 0.4, rootY + wingBackY * 0.4, rootZ + wingBackZ * 0.4);
        for (int side = -1; side <= 1; side += 2) {
            wingSide = side;
            if (style.equals("Dragon")) dragon(color, tip, alpha);
            else if (style.equals("Fairy")) fairy(color, tip, alpha);
            else if (style.equals("Butterfly")) butterfly(color, tip, alpha);
            else if (style.equals("Demon")) demon(color, tip, alpha);
            else if (style.equals("Phoenix")) { angel(color, tip, alpha, true); embers(tip, alpha); }
            else if (style.equals("Crystal")) crystal(color, tip, alpha);
            else if (style.equals("Energy")) energy(color, tip, alpha);
            else if (style.equals("Mecha")) mecha(color, tip, alpha);
            else if (style.equals("Bone")) bones(color, tip, alpha);
            else angel(color, tip, alpha, false);
        }
    }

    /** {main, tip} colours for styles that have their own; -1 means use the setting as it is. */
    private static int[] natural(String style) {
        if (style.equals("Butterfly")) return new int[]{0xFF8A1E, 0xFFD94A};
        if (style.equals("Demon")) return new int[]{0x35101C, 0xFF2D45};
        if (style.equals("Phoenix")) return new int[]{0xFFD65A, 0xFF3D0A};
        if (style.equals("Crystal")) return new int[]{0x8FE9FF, 0xB48CFF};
        if (style.equals("Energy")) return new int[]{0x35F2FF, 0x8A5CFF};
        if (style.equals("Mecha")) return new int[]{0x3E4656, 0x35FFB0};
        if (style.equals("Bone")) return new int[]{0xE8E0CC, 0x6CFFC4};
        return new int[]{-1, -1};
    }

    /** A point on the wing: out from the spine, up from the shoulder, with an extra step back to layer pieces. */
    private double[] wing(double out, double up, double layer) {
        out *= wingSize; up *= wingSize;
        // The further out, the more the beat bends the wing.
        double fold = wingFold * (0.75 + 0.3 * Math.min(1, out / 1.4));
        double side = wingSide * (0.1 + Math.cos(fold) * out), back = 0.2 + Math.sin(fold) * out + layer;
        return new double[]{rootX + wingRightX * side + wingUpX * up + wingBackX * back,
                rootY + wingUpY * up + wingBackY * back,
                rootZ + wingRightZ * side + wingUpZ * up + wingBackZ * back};
    }

    private void piece(double[] a, double[] b, double[] c, double[] d, int ca, int cb, int cc, int cd) {
        q.corner(a[0], a[1], a[2], ca); q.corner(b[0], b[1], b[2], cb);
        q.corner(c[0], c[1], c[2], cc); q.corner(d[0], d[1], d[2], cd);
    }

    private void bone(double[] a, double[] b, double halfA, double halfB, int color, double alpha) {
        q.beam(a[0], a[1], a[2], b[0], b[1], b[2], halfA * wingSize, halfB * wingSize,
                argb(color, alpha), argb(color, alpha));
    }

    /** {out, up} along the top edge of a feathered wing, from the shoulder (0) to the tip (1). */
    private static double[] arch(double s) {
        return new double[]{1.5 * s, 0.62 * Math.sin(s * Math.PI * 0.82) - 0.08 * s};
    }

    /** Layered feathers. On fire, they lick and flicker like flames. */
    private void angel(int color, int tip, double alpha, boolean fire) {
        // Long flight feathers first, then two shorter rows laid over them.
        int[] count = {15, 13, 11};
        double[] length = {0.82, 0.5, 0.27}, width = {0.085, 0.08, 0.07};
        for (int row = 0; row < 3; row++) {
            for (int i = count[row] - 1; i >= 0; i--) {
                double s = (i + 0.4) / count[row];
                double[] root = arch(s);
                double lean = 0.12 + 1.05 * s * s;
                double long_ = length[row] * (0.55 + 0.6 * Math.sin(Math.PI * Math.min(1, s * 0.82 + 0.1)));
                double dx = Math.sin(lean), dy = -Math.cos(lean), wide = width[row];
                double flutter = Math.sin(time * 3 + i * 0.7) * 0.012;
                if (fire) {
                    flutter = Math.sin(time * 9 + i * 1.9 + row * 2) * 0.035;
                    long_ *= 1.02 + 0.2 * Math.sin(time * 7 + i * 2.7 + row) + (i % 3 == 0 ? 0.16 : 0);
                    wide *= 0.8;
                }
                double layer = 0.012 * row + 0.0015 * i;
                double[] a = wing(root[0] - wide * 0.7, root[1] + 0.02, layer);
                double[] b = wing(root[0] + wide * 0.7, root[1] + 0.02, layer);
                double[] c = wing(root[0] + dx * long_ * 0.78 + wide * 0.65, root[1] + dy * long_ * 0.78 + flutter, layer);
                double[] d = wing(root[0] + dx * long_ * 0.78 - wide * 0.55, root[1] + dy * long_ * 0.78 + flutter, layer);
                double[] end = wing(root[0] + dx * long_, root[1] + dy * long_ + flutter, layer);
                if (fire && wings.on("glow") && row == 0)
                    bone(wing(root[0], root[1], layer), end, 0.09, 0.01, tip, alpha * 0.2);
                int near = mix(color, tip, row == 0 ? 0.15 : 0), far = mix(color, tip, row == 0 ? 1 : 0.4 - row * 0.15);
                int base = argb(near, alpha * 0.96), mid = argb(far, alpha * 0.9);
                piece(a, b, c, d, base, base, mid, mid);
                piece(d, c, end, end, mid, mid, argb(far, alpha * 0.55), argb(far, alpha * 0.55));
                // A thin pale spine down each feather keeps them apart.
                bone(wing(root[0], root[1], layer + 0.004), end, 0.006, 0.002, mix(far, 0xFFFFFF, 0.6), alpha * 0.75);
            }
        }
        double[] previous = wing(arch(0)[0], arch(0)[1], 0.05);
        for (int i = 1; i <= 12; i++) {
            double[] at = arch(i / 12.0), now = wing(at[0], at[1], 0.05);
            bone(previous, now, 0.045 * (1 - (i - 1) / 14.0), 0.045 * (1 - i / 14.0), mix(color, 0xFFFFFF, 0.5), alpha);
            if (wings.on("glow"))
                bone(previous, now, 0.14, 0.14, tip, alpha * 0.16);
            previous = now;
        }
    }

    private static final double[][] DRAGON_TIPS = {{1.75, 0.34}, {1.55, -0.28}, {1.12, -0.66}, {0.62, -0.78}, {0.12, -0.55}};

    private void dragon(int color, int tip, double alpha) {
        double[] shoulder = wing(0, 0, 0), elbow = wing(0.5, 0.46, 0.02), wrist = wing(0.92, 0.62, 0.02);
        int skin = argb(color, alpha * 0.86), edge = argb(mix(color, tip, 0.55), alpha * 0.72);
        for (int i = 0; i + 1 < DRAGON_TIPS.length; i++) {
            double[] from = DRAGON_TIPS[i], to = DRAGON_TIPS[i + 1];
            double[] root = i < 3 ? wrist : i == 3 ? elbow : shoulder;
            double[] previous = wing(from[0], from[1], 0);
            // The skin between two fingers sags towards the wrist in a smooth scallop.
            for (int k = 1; k <= 8; k++) {
                double s = k / 8.0, sag = 0.2 * Math.sin(Math.PI * s);
                double out = from[0] + (to[0] - from[0]) * s, up = from[1] + (to[1] - from[1]) * s;
                double[] now = wing(out + (0.72 - out) * sag, up + (0.3 - up) * sag, 0);
                piece(root, root, now, previous, skin, skin, edge, edge);
                bone(previous, now, 0.008, 0.008, tip, alpha * 0.9);
                previous = now;
            }
            if (i >= 2) piece(shoulder, elbow, root, root, skin, skin, skin, skin);
        }
        piece(shoulder, elbow, wrist, wrist, skin, skin, skin, skin);
        int frame = mix(color, 0x000000, 0.45);
        bone(shoulder, elbow, 0.07, 0.055, frame, alpha);
        bone(elbow, wrist, 0.055, 0.045, frame, alpha);
        for (int i = 0; i < 4; i++) bone(wrist, wing(DRAGON_TIPS[i][0], DRAGON_TIPS[i][1], 0.01), 0.032, 0.006, frame, alpha);
        bone(wrist, wing(1.0, 0.84, 0.02), 0.03, 0.002, tip, alpha);
        if (wings.on("glow"))
            for (int i = 0; i < 4; i++)
                bone(wrist, wing(DRAGON_TIPS[i][0], DRAGON_TIPS[i][1], 0.012), 0.07, 0.03, tip, alpha * 0.14);
    }

    /** One rounded, see-through lobe with veins, aimed at an angle from the shoulder. */
    private void lobe(double angle, double long_, double wide, int color, int tip, double alpha) {
        double c = Math.cos(angle), s = Math.sin(angle);
        double[] root = wing(0, 0, 0), previous = null;
        double shimmer = 0.9 + 0.1 * Math.sin(time * 5 + angle * 4);
        for (int i = 0; i <= 24; i++) {
            double a = i * TAU / 24;
            double along = (1 - Math.cos(a)) / 2 * long_;
            double across = Math.sin(a) * wide * (0.35 + 0.65 * along / long_);
            double[] now = wing(c * along - s * across, s * along + c * across, 0);
            if (previous != null) {
                int rim = argb(tip, alpha * 0.5 * shimmer);
                piece(root, root, now, previous, argb(color, alpha * 0.1), argb(color, alpha * 0.1), rim, rim);
                bone(previous, now, 0.009, 0.009, mix(tip, 0xFFFFFF, 0.5), alpha * 0.95);
                if (wings.on("glow")) bone(previous, now, 0.045, 0.045, tip, alpha * 0.18);
            }
            previous = now;
        }
        for (int vein = -1; vein <= 1; vein++) {
            double end = long_ * (vein == 0 ? 0.88 : 0.68), spread = vein * wide * 0.5;
            bone(root, wing(c * end - s * spread, s * end + c * spread, 0.003), 0.007, 0.001,
                    mix(color, 0xFFFFFF, 0.6), alpha * 0.65);
        }
    }

    private void fairy(int color, int tip, double alpha) {
        lobe(0.62, 1.45, 0.42, color, tip, alpha);
        lobe(-0.62, 0.95, 0.3, color, tip, alpha);
        if (!wings.on("glow")) return;
        // Dust that sifts down from the wings.
        for (int i = 0; i < 9; i++) {
            double fall = (time * 0.5 + hash(i, 231)) % 1;
            double[] p = wing(0.2 + 1.1 * hash(i, 232), 0.5 - fall * 1.4, 0.03);
            q.sparkle(p[0], p[1], p[2], 0.025, argb(mix(tip, 0xFFFFFF, 0.5), alpha * Math.sin(Math.PI * fall)));
        }
    }

    private static final double[][] UPPER_LOBE = {{0.18, 0.34}, {0.55, 0.78}, {1.05, 0.95}, {1.45, 0.82},
            {1.5, 0.52}, {1.28, 0.18}, {0.9, 0.04}, {0.45, -0.01}};
    private static final double[][] LOWER_LOBE = {{0.4, -0.05}, {0.82, -0.14}, {0.98, -0.42}, {0.86, -0.72},
            {0.58, -0.86}, {0.44, -0.66}, {0.24, -0.52}, {0.08, -0.25}};

    private void butterfly(int color, int tip, double alpha) {
        scales(UPPER_LOBE, color, tip, alpha);
        scales(LOWER_LOBE, color, tip, alpha);
    }

    /** One painted butterfly lobe: bright inside, a dark border with pale dots, and veins. */
    private void scales(double[][] outline, int color, int tip, double alpha) {
        double[] root = wing(0, 0, 0);
        int dark = mix(color, 0x000000, 0.82);
        double[] from = {0, 0};
        for (int i = 0; i <= outline.length; i++) {
            double[] to = i < outline.length ? outline[i] : new double[]{0, 0};
            for (int k = 1; k <= 3; k++) {
                double s0 = (k - 1) / 3.0, s1 = k / 3.0;
                double ou = from[0] + (to[0] - from[0]) * s0, uu = from[1] + (to[1] - from[1]) * s0;
                double ov = from[0] + (to[0] - from[0]) * s1, uv = from[1] + (to[1] - from[1]) * s1;
                double[] a = wing(ou * 0.62, uu * 0.62, 0), b = wing(ov * 0.62, uv * 0.62, 0);
                double[] c = wing(ou * 0.86, uu * 0.86, 0), d = wing(ov * 0.86, uv * 0.86, 0);
                double[] e = wing(ou, uu, 0), f = wing(ov, uv, 0);
                int inner = argb(tip, alpha * 0.95), mid = argb(color, alpha * 0.95), rim = argb(dark, alpha * 0.96);
                piece(root, root, b, a, inner, inner, mid, mid);
                piece(a, b, d, c, mid, mid, mid, mid);
                piece(c, d, f, e, rim, rim, rim, rim);
                bone(e, f, 0.012, 0.012, dark, alpha);
                if (wings.on("glow")) bone(e, f, 0.06, 0.06, tip, alpha * 0.14);
            }
            if (i < outline.length) {
                bone(root, wing(to[0] * 0.86, to[1] * 0.86, 0.004), 0.011, 0.004, dark, alpha * 0.85);
                if (i > 0 && i < outline.length - 1) {
                    double[] dot = wing(to[0] * 0.925, to[1] * 0.925, 0.006);
                    q.glow(dot[0], dot[1], dot[2], 0.028 * wingSize, argb(0xFFFFFF, alpha * 0.95));
                }
            }
            from = to;
        }
    }

    private static final double[][] DEMON_TIPS = {{1.62, 0.78}, {1.58, 0.12}, {1.2, -0.42}, {0.72, -0.68}, {0.16, -0.5}};

    private void demon(int color, int tip, double alpha) {
        double[] shoulder = wing(0, 0, 0), elbow = wing(0.4, 0.55, 0.02), wrist = wing(0.82, 0.92, 0.02);
        for (int i = 0; i + 1 < DEMON_TIPS.length; i++) {
            double[] from = DEMON_TIPS[i], to = DEMON_TIPS[i + 1];
            double[] root = i < 3 ? wrist : i == 3 ? elbow : shoulder;
            double[] previous = wing(from[0], from[1], 0);
            for (int k = 1; k <= 8; k++) {
                double s = k / 8.0;
                // Deep, ragged cuts between the fingers.
                double sag = 0.4 * Math.sin(Math.PI * s) + (k % 2 == 1 ? 0.07 : 0);
                double out = from[0] + (to[0] - from[0]) * s, up = from[1] + (to[1] - from[1]) * s;
                double[] now = wing(out + (0.66 - out) * sag, up + (0.34 - up) * sag, 0);
                int skin = argb(color, alpha * 0.95), edge = argb(mix(color, tip, 0.3), alpha * 0.9);
                piece(root, root, now, previous, skin, skin, edge, edge);
                bone(previous, now, 0.01, 0.01, tip, alpha * 0.85);
                if (wings.on("glow")) bone(previous, now, 0.05, 0.05, tip, alpha * 0.14);
                previous = now;
            }
            if (i >= 2) piece(shoulder, elbow, root, root, argb(color, alpha * 0.95), argb(color, alpha * 0.95),
                    argb(color, alpha * 0.95), argb(color, alpha * 0.95));
        }
        int skin = argb(color, alpha * 0.95);
        piece(shoulder, elbow, wrist, wrist, skin, skin, skin, skin);
        int frame = mix(color, 0x000000, 0.5);
        bone(shoulder, elbow, 0.085, 0.065, frame, alpha);
        bone(elbow, wrist, 0.065, 0.05, frame, alpha);
        for (int i = 0; i < 4; i++) {
            double[] end = wing(DEMON_TIPS[i][0], DEMON_TIPS[i][1], 0.01);
            bone(wrist, end, 0.038, 0.004, frame, alpha);
            // A vein of light running along each finger.
            double throb = 0.55 + 0.45 * Math.sin(time * 2.6 - i * 0.8);
            bone(wing(0.82, 0.92, 0.03), wing(DEMON_TIPS[i][0] * 0.94, DEMON_TIPS[i][1] * 0.94, 0.03),
                    0.009, 0.002, tip, alpha * throb);
        }
        bone(wrist, wing(0.78, 1.18, 0.02), 0.045, 0.001, tip, alpha);
    }

    /** {angle, length} of each shard, from the highest down. */
    private static final double[][] SHARDS = {{1.0, 1.15}, {0.66, 1.5}, {0.33, 1.38}, {0.0, 1.1}, {-0.36, 0.92},
            {-0.74, 0.74}, {-1.12, 0.55}};

    private void crystal(int color, int tip, double alpha) {
        for (int i = 0; i < SHARDS.length; i++) {
            double angle = SHARDS[i][0] + Math.sin(time * 1.3 + i) * 0.025, length = SHARDS[i][1];
            double c = Math.cos(angle), s = Math.sin(angle), bob = Math.sin(time * 1.9 + i * 1.1) * 0.025;
            // Each shard floats a little way off the back.
            double near = 0.2 + bob, wide = 0.075 + 0.025 * (length - 0.5), belly = near + (length - near) * 0.34;
            double[] start = wing(c * near, s * near, 0.002 * i);
            double[] left = wing(c * belly - s * wide, s * belly + c * wide, 0.002 * i);
            double[] right = wing(c * belly + s * wide, s * belly - c * wide, 0.002 * i);
            double[] end = wing(c * length, s * length, 0.002 * i);
            double[] ridge = wing(c * belly, s * belly, 0.03 + 0.002 * i);
            int light = mix(color, 0xFFFFFF, 0.45), deep = mix(color, tip, 0.8);
            piece(start, left, ridge, ridge, argb(color, alpha * 0.62), argb(light, alpha * 0.82), argb(light, alpha * 0.9), argb(light, alpha * 0.9));
            piece(left, end, ridge, ridge, argb(light, alpha * 0.82), argb(tip, alpha * 0.85), argb(color, alpha * 0.8), argb(color, alpha * 0.8));
            piece(end, right, ridge, ridge, argb(tip, alpha * 0.85), argb(deep, alpha * 0.7), argb(deep, alpha * 0.75), argb(deep, alpha * 0.75));
            piece(right, start, ridge, ridge, argb(deep, alpha * 0.7), argb(color, alpha * 0.55), argb(color, alpha * 0.65), argb(color, alpha * 0.65));
            double[][] rim = {start, left, end, right, start};
            for (int k = 0; k < 4; k++) bone(rim[k], rim[k + 1], 0.007, 0.007, mix(light, 0xFFFFFF, 0.5), alpha * 0.95);
            bone(ridge, end, 0.006, 0.001, 0xFFFFFF, alpha * 0.8);
            if (wings.on("glow")) {
                bone(start, end, 0.11, 0.02, color, alpha * 0.16);
                double glint = Math.pow(Math.max(0, Math.sin(time * 2.2 - i * 0.9)), 8);
                q.sparkle(end[0], end[1], end[2], 0.07 * wingSize, argb(0xFFFFFF, alpha * glint));
            }
        }
    }

    private void energy(int color, int tip, double alpha) {
        for (int i = 0; i < 7; i++) {
            double angle = 0.98 - i * 0.34;
            double length = 1.72 - Math.abs(i - 1.4) * 0.19;
            double flow = 0.82 + 0.18 * Math.sin(time * 4 - i * 0.9);
            int shade = mix(color, tip, i / 6.0);
            double[] previous = null;
            double width = 0;
            for (int k = 0; k <= 10; k++) {
                double s = k / 10.0, r = 0.22 + (length - 0.22) * s * flow;
                // The blades curve upwards towards their ends.
                double bent = angle + 0.28 * s * s;
                double[] now = wing(Math.cos(bent) * r, Math.sin(bent) * r, 0.003 * i);
                double w = 0.052 * Math.sin(Math.PI * (0.12 + 0.88 * s));
                if (previous != null) {
                    double fade = alpha * (1 - 0.45 * s);
                    bone(previous, now, width, w, shade, fade * 0.9);
                    bone(previous, now, width * 0.3, w * 0.3, mix(shade, 0xFFFFFF, 0.75), fade);
                    if (wings.on("glow")) bone(previous, now, width * 2.8, w * 2.8, shade, fade * 0.18);
                }
                previous = now;
                width = w;
            }
            // A pulse of light travels out along each blade.
            double at = (time * 0.7 + i * 0.13) % 1, r = 0.22 + (length - 0.22) * at * flow, bent = angle + 0.28 * at * at;
            double[] spark = wing(Math.cos(bent) * r, Math.sin(bent) * r, 0.02);
            q.glow(spark[0], spark[1], spark[2], 0.07 * wingSize, argb(0xFFFFFF, alpha * Math.sin(Math.PI * at) * 0.8));
        }
        if (wings.on("glow")) {
            double[] core = wing(0.1, 0.02, 0);
            q.glow(core[0], core[1], core[2], 0.2 * wingSize, argb(color, alpha * 0.5));
        }
    }

    private void mecha(int color, int tip, double alpha) {
        double[] shoulder = wing(0, 0.02, 0), joint = wing(0.5, 0.42, 0.01), wrist = wing(1.18, 0.56, 0.01);
        double throb = 0.7 + 0.3 * Math.sin(time * 4);
        for (int i = 0; i < 6; i++) {
            double s = i / 5.0;
            double[] hinge = {0.34 + 0.84 * s, 0.28 + 0.28 * Math.min(1, s * 1.5)};
            double angle = -1.45 + 1.15 * s + Math.sin(time * 1.5 + i * 0.5) * 0.02;
            double length = 0.62 + 0.45 * s, c = Math.cos(angle), sn = Math.sin(angle), wide = 0.075;
            double layer = 0.004 * i;
            double[] a = wing(hinge[0] - wide, hinge[1], layer), b = wing(hinge[0] + wide, hinge[1], layer);
            double[] d = wing(hinge[0] + c * length * 0.82 - wide * 0.8, hinge[1] + sn * length * 0.82, layer);
            double[] e = wing(hinge[0] + c * length * 0.82 + wide * 0.8, hinge[1] + sn * length * 0.82, layer);
            double[] end = wing(hinge[0] + c * (length + 0.14) + wide * 0.8, hinge[1] + sn * (length + 0.14), layer);
            int steel = argb(color, alpha * 0.97), shade = argb(mix(color, 0x000000, 0.4), alpha * 0.97);
            piece(a, b, e, d, steel, steel, shade, shade);
            piece(d, e, end, end, shade, shade, shade, shade);
            double[][] rim = {a, d, end, e, b};
            for (int k = 0; k < 4; k++) bone(rim[k], rim[k + 1], 0.008, 0.008, mix(color, 0xFFFFFF, 0.45), alpha);
            double[] lightFrom = wing(hinge[0] + c * length * 0.18, hinge[1] + sn * length * 0.18, layer + 0.012);
            double[] lightTo = wing(hinge[0] + c * length * 0.78, hinge[1] + sn * length * 0.78, layer + 0.012);
            bone(lightFrom, lightTo, 0.016, 0.01, tip, alpha * throb);
            if (wings.on("glow")) {
                bone(lightFrom, lightTo, 0.06, 0.04, tip, alpha * 0.2 * throb);
                // A small exhaust flare under every plate.
                double flare = 0.12 + 0.05 * Math.sin(time * 17 + i * 2);
                double[] tail = wing(hinge[0] + c * (length + 0.14 + flare) + wide * 0.8,
                        hinge[1] + sn * (length + 0.14 + flare), layer);
                bone(end, tail, 0.035, 0.001, tip, alpha * 0.65);
            }
        }
        int dark = mix(color, 0x000000, 0.3);
        bone(shoulder, joint, 0.075, 0.06, dark, alpha);
        bone(joint, wrist, 0.06, 0.035, dark, alpha);
        bone(wing(0, 0.04, 0.04), wing(0.5, 0.44, 0.04), 0.012, 0.012, tip, alpha * throb);
        bone(wing(0.5, 0.44, 0.04), wing(1.18, 0.57, 0.04), 0.012, 0.006, tip, alpha * throb);
        for (double[] p : new double[][]{joint, wrist}) q.glow(p[0], p[1], p[2], 0.075 * wingSize, argb(tip, alpha * 0.9));
    }

    /** {out, up} of the knuckle and the end of each finger bone. */
    private static final double[][][] FINGERS = {{{1.4, 0.74}, {1.78, 0.3}}, {{1.33, 0.4}, {1.52, -0.22}},
            {{1.08, 0.22}, {1.08, -0.6}}, {{0.78, 0.18}, {0.58, -0.68}}};

    private void bones(int color, int tip, double alpha) {
        double[] shoulder = wing(0, 0, 0), elbow = wing(0.48, 0.46, 0.01), wrist = wing(0.94, 0.62, 0.01);
        int shade = mix(color, 0x000000, 0.22);
        bone(shoulder, elbow, 0.055, 0.038, color, alpha);
        bone(elbow, wrist, 0.042, 0.032, color, alpha);
        bone(wing(0.04, -0.04, 0), wing(0.5, 0.36, 0), 0.02, 0.016, shade, alpha);
        for (double[][] finger : FINGERS) {
            double[] knuckle = wing(finger[0][0], finger[0][1], 0.012), end = wing(finger[1][0], finger[1][1], 0.012);
            bone(wrist, knuckle, 0.03, 0.019, color, alpha);
            bone(knuckle, end, 0.02, 0.002, shade, alpha);
            q.glow(knuckle[0], knuckle[1], knuckle[2], 0.038 * wingSize, argb(color, alpha));
            if (wings.on("glow")) {
                bone(wrist, knuckle, 0.085, 0.065, tip, alpha * 0.13);
                bone(knuckle, end, 0.065, 0.015, tip, alpha * 0.13);
                double drift = (time * 0.6 + hash((int) (finger[1][0] * 40), 241)) % 1;
                double[] wisp = wing(finger[1][0], finger[1][1] - drift * 0.35, 0.03);
                q.glow(wisp[0], wisp[1], wisp[2], 0.05 * wingSize, argb(tip, alpha * Math.sin(Math.PI * drift) * 0.8));
            }
        }
        for (double[] p : new double[][]{shoulder, elbow, wrist})
            q.glow(p[0], p[1], p[2], 0.065 * wingSize, argb(color, alpha));
        bone(wrist, wing(1.02, 0.9, 0.01), 0.025, 0.001, color, alpha);
    }

    /** Embers that break off the burning feathers and rise. */
    private void embers(int tip, double alpha) {
        if (!wings.on("glow")) return;
        for (int i = 0; i < 14; i++) {
            double rise = (time * (0.35 + 0.3 * hash(i, 251)) + hash(i, 252)) % 1;
            double[] p = wing(0.2 + 1.35 * hash(i, 253), -0.5 + 0.7 * hash(i, 254) + rise * 0.75, 0.04 + rise * 0.18);
            q.glow(p[0], p[1], p[2], 0.035 * (1 - rise * 0.6) * wingSize,
                    argb(mix(0xFFF2B0, tip, rise), alpha * Math.sin(Math.PI * rise)));
        }
    }

    // ---------------------------------------------------------------- sword swing

    private void swing(Burst b, double t) {
        int color = rgb(blade), second = rgb2(blade);
        String style = blade.pick("style");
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
        if (style.equals("Twin")) {
            // A second, slimmer cut just inside the first.
            for (int i = 0; i < segments; i++) {
                double s0 = tail + (Math.min(1, head) - tail) * i / segments,
                        s1 = tail + (Math.min(1, head) - tail) * (i + 1) / segments;
                double a0 = yaw + Math.toRadians(-62 + s0 * 124), a1 = yaw + Math.toRadians(-62 + s1 * 124);
                q.streak(-Math.sin(a0) * 1.3, -0.3 - s0 * 0.4, Math.cos(a0) * 1.3,
                        -Math.sin(a1) * 1.3, -0.3 - s1 * 0.4, Math.cos(a1) * 1.3, 0.014 * size, second,
                        fade * i / segments, fade * (i + 1) / segments);
            }
        } else if (style.equals("Flame")) {
            for (int i = 0; i < 26; i++) {
                double s = hash(b.seed, i);
                if (s > head) continue;
                double angle = yaw + Math.toRadians(-62 + s * 124), up = t * (0.2 + 0.5 * hash(b.seed, i + 40));
                double reach = 1.5 + 0.18 * (hash(b.seed, i + 60) - 0.5);
                double x = -Math.sin(angle) * reach, y = -0.12 - s * 0.55 + up, z = Math.cos(angle) * reach;
                int paint = mix(color, second, t);
                q.glow(x, y, z, 0.13 * size * (1 - t * 0.6), argb(paint, fade * 0.65));
                q.beam(x, y, z, x, y + 0.16 * size * (1 - t), z, 0.035 * size * (1 - t), 0,
                        argb(mix(paint, 0xFFFFFF, 0.4), fade), argb(paint, 0));
            }
        } else if (style.equals("Lightning")) {
            double px = 0, py = 0, pz = 0;
            for (int i = 0; i <= 7; i++) {
                double s = tail + (Math.min(1, head) - tail) * i / 7;
                double angle = yaw + Math.toRadians(-62 + s * 124);
                double x = -Math.sin(angle) * 1.65, y = -0.12 - s * 0.55, z = Math.cos(angle) * 1.65;
                if (i > 0) q.bolt(px, py, pz, x, y, z, 3, 0.2 * size, b.seed * 23 + b.age + i * 7, 0.009 * size,
                        second, fade);
                px = x; py = y; pz = z;
            }
        } else if (style.equals("Sparks")) {
            for (int i = 0; i < 14; i++) {
                double s = hash(b.seed, i);
                if (s > head) continue;
                double angle = yaw + Math.toRadians(-62 + s * 124);
                double reach = 1.65 + t * (0.25 + 0.6 * hash(b.seed, i + 40));
                double y = -0.12 - s * 0.55 + (hash(b.seed, i + 80) - 0.5) * 0.5 * t - 0.4 * t * t;
                double dx = -Math.sin(angle), dz = Math.cos(angle);
                q.streak(dx * (reach - 0.12), y, dz * (reach - 0.12), dx * reach, y, dz * reach, 0.008 * size,
                        second, 0, fade);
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

    static double hash(int i, int salt) {
        double v = Math.sin(i * 127.1 + salt * 311.7) * 43758.5453;
        return v - Math.floor(v);
    }
}
