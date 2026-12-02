package dev.nexora.core.fx;

import static dev.nexora.core.fx.BodyEffects.hash;
import static dev.nexora.core.fx.Quads.argb;
import static dev.nexora.core.fx.Quads.clamp;
import static dev.nexora.core.fx.Quads.mix;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;
import dev.nexora.core.fx.WorldEffects.Burst;
import dev.nexora.core.fx.WorldView.Target;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** What appears on the things you attack, and when one of them is eliminated. */
final class ImpactArt {
    private static final double TAU = Math.PI * 2;
    private final Nexora nx;
    private final Quads q;
    private WorldView view;

    ImpactArt(Nexora nx, Quads q) { this.nx = nx; this.q = q; }

    /** Every other piece takes the second colour when Two colors is on. */
    private int tone(Module m, int index) {
        String id = index % 2 == 1 && m.on("two_tone") ? "color2" : "color";
        return m.color(id, nx.prefs.accentColor()) & 0xFFFFFF;
    }

    private static double easeOut(double t) { return 1 - (1 - t) * (1 - t) * (1 - t); }

    // ---------------------------------------------------------------- hit

    void hit(WorldView v, Module hit, Burst b, double t) {
        view = v;
        int color = tone(hit, 0), other = tone(hit, 1);
        double size = hit.num("size"), x = b.x - view.x, y = b.y - view.y, z = b.z - view.z;
        double fade = (1 - t * t) * q.near(x, y, z), out = easeOut(t);
        int amount = (int) hit.num("amount");
        switch (hit.pick("style")) {
            case "Ring":
                q.halo(x, y, z, 0.15 + out * 0.75 * size, 0.1 * size, argb(color, fade));
                if (t > 0.18) q.halo(x, y, z, 0.15 + (out - 0.18) * 0.55 * size, 0.06 * size, argb(other, fade * 0.7));
                break;
            case "Spiral":
                for (int strand = 0; strand < 2; strand++) {
                    double px = 0, py = 0, pz = 0, pa = 0;
                    for (int i = 0; i <= amount; i++) {
                        double s = i / (double) amount, a = s * TAU * 1.5 + strand * Math.PI + t * 4;
                        double r = 0.35 + 0.35 * out;
                        double cx = x + Math.cos(a) * r, cy = y - 0.7 + 1.4 * s * Math.min(1, out * 1.4),
                                cz = z + Math.sin(a) * r;
                        double alpha = fade * (0.2 + 0.8 * s);
                        if (i > 0) q.streak(px, py, pz, cx, cy, cz, 0.018 * size, tone(hit, strand), pa, alpha);
                        px = cx; py = cy; pz = cz; pa = alpha;
                    }
                }
                break;
            case "Stars":
            case "Hearts": {
                boolean hearts = hit.pick("style").equals("Hearts");
                int count = Math.max(3, amount / 3);
                for (int i = 0; i < count; i++) {
                    double a = i * 2.399963 + b.seed, far = (0.25 + 0.75 * hash(b.seed, i)) * size * out;
                    double lift = (hash(b.seed, i + 30) - 0.35) * 0.9 * size * out + (hearts ? 0.55 * t : -0.5 * t * t);
                    double px = x + Math.cos(a) * far, py = y + lift, pz = z + Math.sin(a) * far;
                    double big = (0.07 + 0.07 * hash(b.seed, i + 60)) * size * (1 - 0.4 * t);
                    double spin = hearts ? 0.25 * Math.sin(t * 6 + i) : t * 5 * (i % 2 == 0 ? 1 : -1);
                    q.charm(px, py, pz, hearts ? Quads.HEART : Quads.STAR, big, spin, tone(hit, i), fade);
                }
                q.glow(x, y, z, 0.3 * size, argb(color, fade * (1 - t) * 0.6));
                break;
            }
            case "Shatter": {
                // Thin glassy splinters that spin as they fly apart and fall.
                for (int i = 0; i < amount; i++) {
                    double yy = 1 - 2 * (i + 0.5) / amount, flat = Math.sqrt(1 - yy * yy), a = i * 2.399963 + b.seed;
                    double far = (0.2 + (0.7 + 0.5 * hash(b.seed, i)) * out) * size;
                    double px = x + Math.cos(a) * flat * far, py = y + yy * far - 0.8 * t * t,
                            pz = z + Math.sin(a) * flat * far;
                    double long_ = (0.07 + 0.1 * hash(b.seed, i + 9)) * size, spin = t * 7 + i;
                    double ex = Math.cos(spin) * long_, ey = Math.sin(spin * 1.3) * long_, ez = Math.sin(spin) * long_;
                    int glass = tone(hit, i);
                    q.corner(px + ex, py + ey, pz + ez, argb(mix(glass, 0xFFFFFF, 0.7), fade));
                    q.corner(px - ez * 0.35, py + long_ * 0.3, pz + ex * 0.35, argb(glass, fade * 0.8));
                    q.corner(px - ex, py - ey, pz - ez, argb(glass, fade * 0.35));
                    q.corner(px + ez * 0.35, py - long_ * 0.3, pz - ex * 0.35, argb(glass, fade * 0.8));
                }
                q.halo(x, y, z, 0.1 + out * 0.5 * size, 0.04 * size, argb(color, fade * (1 - t)));
                break;
            }
            case "Lightning": {
                int forks = Math.max(3, amount / 4), flicker = b.seed * 17 + b.age / 2;
                for (int i = 0; i < forks; i++) {
                    double yy = 1 - 2 * (i + 0.5) / forks, flat = Math.sqrt(1 - yy * yy), a = i * 2.399963 + b.seed;
                    double far = (0.4 + 0.8 * out) * size;
                    q.bolt(x, y, z, x + Math.cos(a) * flat * far, y + yy * far, z + Math.sin(a) * flat * far,
                            5, 0.3 * size, flicker + i * 13, 0.012 * size, tone(hit, i), fade);
                }
                q.glow(x, y, z, 0.45 * size, argb(color, fade * (1 - t) * 0.9));
                break;
            }
            default:
                q.glow(x, y, z, 0.3 * size * (1 + out), argb(color, fade * (1 - t) * 0.7));
                shards(hit, b, x, y, z, amount, 1.15 * size, 0.018 * size, out, fade, 0.35 * t * t);
        }
    }

    /** Streaks flying outwards from a point, spread evenly with a little variation. */
    private void shards(Module m, Burst b, double x, double y, double z, int amount, double reach, double half,
                        double out, double fade, double drop) {
        for (int i = 0; i < amount; i++) {
            double yy = 1 - 2 * (i + 0.5) / amount, flat = Math.sqrt(1 - yy * yy), a = i * 2.399963 + b.seed;
            double dx = Math.cos(a) * flat, dz = Math.sin(a) * flat;
            double far = reach * out * (0.55 + 0.45 * hash(b.seed, i));
            double close = Math.max(0, far - reach * 0.28 * (1 - out * 0.7));
            q.streak(x + dx * close, y + yy * close - drop, z + dz * close,
                    x + dx * far, y + yy * far - drop, z + dz * far, half, tone(m, i), 0, fade);
        }
    }

    // ---------------------------------------------------------------- elimination

    void kill(WorldView v, Module kill, Burst b, double t) {
        view = v;
        int color = tone(kill, 0), other = tone(kill, 1);
        double size = kill.num("size"), x = b.x - view.x, y = b.y - view.y, z = b.z - view.z;
        double fade = 1 - t * t, out = easeOut(t);
        String style = kill.pick("style");
        q.ring(x, y + 0.08, z, 0.3 + out * 2.2 * size, 0.16, 0, TAU, other, fade);
        switch (style) {
            case "Pillar": {
                double height = (0.5 + 5.5 * out) * size;
                column(x, y, z, 0.5 * size * (1 - 0.5 * t), height, color, fade * 0.4);
                column(x, y, z, 0.18 * size * (1 - 0.5 * t), height, mix(color, 0xFFFFFF, 0.6), fade * 0.75);
                for (int i = 0; i < 3; i++) {
                    double h = (t * 1.6 + i / 3.0) % 1;
                    q.ring(x, y + h * height * 0.7, z, 0.7 * size * (1 - h * 0.5), 0.05, 0, TAU, other, fade * (1 - h));
                }
                break;
            }
            case "Lightning Strike": {
                // Strikes, fades, then strikes once more.
                double flash = t < 0.45 ? 1 - t : Math.max(0, 0.75 - (t - 0.45) * 1.5);
                int shape = b.seed * 41 + (t < 0.45 ? 0 : 7) + b.age / 3;
                double top = y + 14 * size;
                q.bolt(x + 0.8, top, z - 0.5, x, y + 0.1, z, 14, 1.1 * size, shape, 0.05 * size, color, flash);
                for (int i = 0; i < 3; i++) {
                    double h = y + (3 + 3.2 * i) * size, a = hash(shape, i + 50) * TAU;
                    q.bolt(x, h, z, x + Math.cos(a) * 2.2 * size, h - 2 * size, z + Math.sin(a) * 2.2 * size,
                            6, 0.6 * size, shape + i * 5, 0.018 * size, other, flash * 0.8);
                }
                q.glow(x, y + 0.6, z, 2 * size, argb(color, flash * 0.75));
                shards(kill, b, x, y + 0.2, z, 22, 1.8 * size, 0.014 * size, out, fade * flash, 0.2 * t * t);
                break;
            }
            case "Fireworks": {
                for (int rocket = 0; rocket < 4; rocket++) {
                    double start = rocket * 0.14, launch = clamp((t - start) / 0.22);
                    double a = rocket * 1.9 + b.seed, wide = rocket == 0 ? 0 : 1.5 * size;
                    double tx = x + Math.cos(a) * wide, tz = z + Math.sin(a) * wide;
                    double ty = y + (2.6 + 1.4 * hash(b.seed, rocket)) * size;
                    if (t < start) continue;
                    int paint = rocket % 2 == 0 ? color : other;
                    if (launch < 1) {
                        double cy = y + (ty - y) * launch;
                        q.streak(x + (tx - x) * launch, cy - 0.6, z + (tz - z) * launch, x + (tx - x) * launch, cy,
                                z + (tz - z) * launch, 0.03 * size, paint, 0, 1);
                        continue;
                    }
                    double age = clamp((t - start - 0.22) / 0.4), spread = easeOut(age), left = 1 - age * age;
                    for (int i = 0; i < 40; i++) {
                        double yy = 1 - 2 * (i + 0.5) / 40, flat = Math.sqrt(1 - yy * yy), turn = i * 2.399963 + rocket;
                        double far = 1.5 * size * spread, near = far * (0.62 + 0.3 * age), drop = 0.9 * age * age;
                        double dx = Math.cos(turn) * flat, dz = Math.sin(turn) * flat;
                        q.streak(tx + dx * near, ty + yy * near - drop, tz + dz * near,
                                tx + dx * far, ty + yy * far - drop, tz + dz * far, 0.028 * size, paint, 0, left);
                    }
                    q.glow(tx, ty, tz, 0.9 * size, argb(paint, left * (1 - age) * 0.8));
                }
                break;
            }
            case "Soul": {
                // A pale shape drifting upwards, with wisps winding around it.
                double rise = y + 0.9 + 2.8 * t * size, appear = clamp(t * 6) * (1 - t);
                q.glow(x, rise, z, 1.05 * size, argb(color, appear * 0.7));
                q.glow(x, rise + 0.05, z, 0.34 * size, argb(mix(color, 0xFFFFFF, 0.7), appear));
                for (int strand = 0; strand < 3; strand++) {
                    double px = 0, py = 0, pz = 0, pa = 0;
                    for (int i = 0; i <= 22; i++) {
                        double s = i / 22.0, a = strand * TAU / 3 + s * 5 - t * 9;
                        double r = (0.12 + 0.55 * s) * size;
                        double cx = x + Math.cos(a) * r, cy = rise - s * 1.8 * size, cz = z + Math.sin(a) * r;
                        double alpha = appear * (1 - s);
                        if (i > 0) q.streak(px, py, pz, cx, cy, cz, 0.05 * size * (1 - s) + 0.006,
                                strand == 1 ? other : color, pa, alpha);
                        px = cx; py = cy; pz = cz; pa = alpha;
                    }
                }
                break;
            }
            case "Vortex": {
                double spin = t * 11, shrink = 1 - 0.75 * t;
                for (int arm = 0; arm < 5; arm++) {
                    double px = 0, py = 0, pz = 0, pa = 0;
                    for (int i = 0; i <= 26; i++) {
                        double s = i / 26.0, a = arm * TAU / 5 + s * 4.2 + spin;
                        double r = (0.15 + 1.9 * s * shrink) * size;
                        double cx = x + Math.cos(a) * r, cy = y + 0.15 + (1 - s) * 2.6 * out * size,
                                cz = z + Math.sin(a) * r;
                        double alpha = fade * Math.sin(Math.PI * clamp(s * 0.9 + 0.05));
                        if (i > 0) q.streak(px, py, pz, cx, cy, cz, 0.022 * size, tone(kill, arm), pa, alpha);
                        px = cx; py = cy; pz = cz; pa = alpha;
                    }
                }
                q.glow(x, y + 0.15 + 2.6 * out * size, z, 0.7 * size, argb(color, fade * 0.8));
                break;
            }
            default:
                q.glow(x, y + 1, z, 1.1 * size * (0.4 + out), argb(color, fade * (1 - t) * 0.8));
                q.halo(x, y + 1, z, 0.2 + out * 1.9 * size, 0.18, argb(other, fade));
                shards(kill, b, x, y + 1, z, 48, 2.4 * size, 0.022 * size, out, fade, 0.5 * t * t);
        }
    }

    private void column(double x, double y, double z, double r, double height, int color, double alpha) {
        for (int i = 0; i < 20; i++) {
            double a = i * TAU / 20, a2 = (i + 1) * TAU / 20;
            q.corner(x + Math.cos(a) * r, y, z + Math.sin(a) * r, argb(color, alpha));
            q.corner(x + Math.cos(a2) * r, y, z + Math.sin(a2) * r, argb(color, alpha));
            q.corner(x + Math.cos(a2) * r, y + height, z + Math.sin(a2) * r, argb(color, 0));
            q.corner(x + Math.cos(a) * r, y + height, z + Math.sin(a) * r, argb(color, 0));
        }
    }
}


/** Custom Hitboxes: restyles each entity's true box. The world's depth test hides it behind walls. */
final class HitboxArt {
    /** The nearest this many are drawn, so a crowd or a pile of items cannot stall the game. */
    static final int LIMIT = 96;
    private static final String[] SHOWN = {"players", "hostile", "passive", "items", "projectiles", "others"};
    private static final String[] COLORS = {"player_color", "hostile_color", "passive_color", "item_color",
            "projectile_color", "other_color"};
    private final Nexora nx;
    private final Quads q;
    private final Module module;
    private double thickness, opacity, half;
    private boolean glow;

    HitboxArt(Nexora nx, Quads q) {
        this.nx = nx; this.q = q;
        module = nx.modules.get("hitboxes");
    }

    double range() { return module.enabled ? module.num("distance") : 0; }

    void render(WorldView v, double time) {
        if (!module.enabled || !v.hitboxesAllowed || v.targets.isEmpty()) return;
        List<Target> wanted = new ArrayList<>();
        double range = module.num("distance");
        double cx = v.cameraX, cy = v.cameraY, cz = v.cameraZ;
        boolean outside = cx * cx + cy * cy + cz * cz > 1;
        for (Target t : v.targets) {
            // Your own box only makes sense once the camera has left your head.
            if (t.self ? !(module.on("self") && outside) : !module.on(SHOWN[t.kind])) continue;
            if (distance(t) <= range) wanted.add(t);
        }
        Collections.sort(wanted, Comparator.comparingDouble(HitboxArt::distance));
        if (wanted.size() > LIMIT) wanted = wanted.subList(0, LIMIT);
        thickness = module.num("thickness");
        double pulse = module.on("pulse") ? 0.72 + 0.28 * Math.sin(time * 3.2) : 1;
        opacity = module.num("opacity") * pulse;
        glow = module.on("glow");
        // Farthest first, so see-through fills stack correctly.
        for (int i = wanted.size() - 1; i >= 0; i--) {
            Target t = wanted.get(i);
            double away = distance(t);
            double fade = Quads.clamp((range - away) / (range * 0.15));
            box(t, away, fade);
        }
    }

    private static double distance(Target t) {
        double x = (t.minX + t.maxX) / 2, y = (t.minY + t.maxY) / 2, z = (t.minZ + t.maxZ) / 2;
        return Math.sqrt(x * x + y * y + z * z);
    }

    private int color(String id) { return module.color(id, nx.prefs.accentColor()) & 0xFFFFFF; }

    private void box(Target t, double away, double fade) {
        int low = color(module.on("by_type") ? COLORS[t.kind] : "color");
        int high = module.on("two_tone") ? color("color2") : low;
        // Lines grow a little with distance so far boxes do not break up into dots.
        half = thickness * Math.max(0.01, away * 0.002);
        double alpha = opacity * fade;
        String style = module.pick("style");
        if (module.on("fill")) faces(t, low, high, module.num("fill_strength") * fade);
        double[] xs = {t.minX, t.maxX}, ys = {t.minY, t.maxY}, zs = {t.minZ, t.maxZ};
        if (style.equals("Footprint")) {
            for (int i = 0; i < 2; i++) {
                edge(xs[0], ys[0], zs[i], xs[1], ys[0], zs[i], low, low, alpha);
                edge(xs[i], ys[0], zs[0], xs[i], ys[0], zs[1], low, low, alpha);
            }
            // Short posts mark the corners and faint corners show how tall it is.
            double post = (t.maxY - t.minY) * 0.18;
            for (int i = 0; i < 4; i++) {
                double x = xs[i & 1], z = zs[i >> 1];
                edge(x, ys[0], z, x, ys[0] + post, z, low, mix(low, high, 0.18), alpha);
                edge(x, ys[1] - post * 0.4, z, x, ys[1], z, high, high, alpha * 0.6);
            }
        } else {
            for (int a = 0; a < 2; a++) {
                for (int b = 0; b < 2; b++) {
                    line(style, xs[0], ys[a], zs[b], xs[1], ys[a], zs[b], a == 0 ? low : high, a == 0 ? low : high, alpha);
                    line(style, xs[a], ys[b], zs[0], xs[a], ys[b], zs[1], b == 0 ? low : high, b == 0 ? low : high, alpha);
                    line(style, xs[a], ys[0], zs[b], xs[a], ys[1], zs[b], low, high, alpha);
                }
            }
        }
        if (t.eye <= 0) return;
        double eyeY = t.minY + t.eye;
        if (module.on("eye")) {
            int shade = color("eye_color");
            for (int i = 0; i < 2; i++) {
                edge(xs[0], eyeY, zs[i], xs[1], eyeY, zs[i], shade, shade, alpha);
                edge(xs[i], eyeY, zs[0], xs[i], eyeY, zs[1], shade, shade, alpha);
            }
        }
        if (module.on("look")) {
            int shade = color("look_color");
            double x = (t.minX + t.maxX) / 2, z = (t.minZ + t.maxZ) / 2, length = module.num("look_length");
            edge(x, eyeY, z, x + t.lookX * length, eyeY + t.lookY * length, z + t.lookZ * length, shade, shade, alpha);
        }
    }

    /** One edge of the box in the chosen style. */
    private void line(String style, double ax, double ay, double az, double bx, double by, double bz,
                      int from, int to, double alpha) {
        if (style.equals("Corners")) {
            double s = 0.26;
            edge(ax, ay, az, at(ax, bx, s), at(ay, by, s), at(az, bz, s), from, mix(from, to, s), alpha);
            edge(at(ax, bx, 1 - s), at(ay, by, 1 - s), at(az, bz, 1 - s), bx, by, bz, mix(from, to, 1 - s), to, alpha);
        } else if (style.equals("Dashed")) {
            double dx = bx - ax, dy = by - ay, dz = bz - az;
            int dashes = Math.max(2, Math.min(9, (int) Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz) / 0.2)));
            // An odd number of equal pieces starts and ends every edge on a dash.
            int pieces = dashes * 2 - 1;
            for (int i = 0; i < pieces; i += 2) {
                double s = i / (double) pieces, e = (i + 1) / (double) pieces;
                edge(at(ax, bx, s), at(ay, by, s), at(az, bz, s), at(ax, bx, e), at(ay, by, e), at(az, bz, e),
                        mix(from, to, s), mix(from, to, e), alpha);
            }
        } else {
            edge(ax, ay, az, bx, by, bz, from, to, alpha);
        }
    }

    private static double at(double a, double b, double s) { return a + (b - a) * s; }

    private void edge(double ax, double ay, double az, double bx, double by, double bz, int from, int to, double alpha) {
        if (glow) q.beam(ax, ay, az, bx, by, bz, half * 3.2, half * 3.2, argb(from, alpha * 0.2), argb(to, alpha * 0.2));
        q.beam(ax, ay, az, bx, by, bz, half, half, argb(from, alpha), argb(to, alpha));
    }

    private void faces(Target t, int low, int high, double alpha) {
        double[] xs = {t.minX, t.maxX}, zs = {t.minZ, t.maxZ};
        int a = argb(low, alpha), b = argb(high, alpha);
        for (int i = 0; i < 2; i++) {
            q.corner(xs[0], t.minY, zs[i], a); q.corner(xs[1], t.minY, zs[i], a);
            q.corner(xs[1], t.maxY, zs[i], b); q.corner(xs[0], t.maxY, zs[i], b);
            q.corner(xs[i], t.minY, zs[0], a); q.corner(xs[i], t.minY, zs[1], a);
            q.corner(xs[i], t.maxY, zs[1], b); q.corner(xs[i], t.maxY, zs[0], b);
            double y = i == 0 ? t.minY : t.maxY;
            int shade = i == 0 ? a : b;
            q.corner(xs[0], y, zs[0], shade); q.corner(xs[1], y, zs[0], shade);
            q.corner(xs[1], y, zs[1], shade); q.corner(xs[0], y, zs[1], shade);
        }
    }
}
