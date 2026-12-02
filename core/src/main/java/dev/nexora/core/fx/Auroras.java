package dev.nexora.core.fx;

import static dev.nexora.core.fx.Quads.argb;
import static dev.nexora.core.fx.Quads.clamp;
import static dev.nexora.core.fx.Quads.mix;
import static dev.nexora.core.fx.Quads.noise;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;

/**
 * Three auroras, which can be combined: curtains (classic or remastered), upright pillars of light,
 * and a corona whose rays meet overhead.
 */
final class Auroras {
    private static final double TAU = Math.PI * 2;
    private final Nexora nx;
    private final Quads q;
    final Module sky, pillars, corona;
    private WorldView view;
    private double time;

    Auroras(Nexora nx, Quads q) {
        this.nx = nx; this.q = q;
        sky = nx.modules.get("sky"); pillars = nx.modules.get("aurora_pillars"); corona = nx.modules.get("aurora_corona");
    }

    void render(WorldView v, double seconds) {
        view = v; time = seconds;
        if (sky.enabled) {
            if (sky.pick("version").equals("Remastered")) remastered();
            else classic();
        }
        if (pillars.enabled) pillars();
        if (corona.enabled) corona();
    }

    private int rgb(Module m, String setting) { return m.color(setting, nx.prefs.accentColor()) & 0xFFFFFF; }

    /** {lower colour, upper colour} */
    int[] palette(Module m) {
        String preset = m.pick("preset");
        switch (preset) {
            case "White": return new int[]{0xF6F9FF, 0xAFC3EE};
            case "Emerald": return new int[]{0x6BFF8E, 0x0E9F8C};
            case "Rose": return new int[]{0xFF7FB5, 0x8A5CFF};
            case "Dusk": return new int[]{0xFF7A59, 0x7B4DFF};
            case "Nebula": return new int[]{0xB45CFF, 0x2E6BFF};
            case "Custom": return new int[]{rgb(m, "color"), rgb(m, "top_color")};
            default: return new int[]{0x35F2A6, 0x4D6DFF};
        }
    }

    /** Strongest at night and still visible, but fainter, by day. */
    private double strength(Module m) {
        double day = SkyMath.dayFactor(SkyMath.celestialAngle(view.timeOfDay, view.partial));
        return m.num("intensity") * (1.15 - 0.6 * (day - 0.2) / 0.8);
    }

    private double radius() { return WorldScene.skyRadius(view); }

    private void dome(double azimuth, double degrees, double radius, int color) {
        double elevation = Math.toRadians(degrees), flat = Math.cos(elevation) * radius;
        q.corner(Math.cos(azimuth) * flat, Math.sin(elevation) * radius, Math.sin(azimuth) * flat, color);
    }

    private void strip(double a0, double a1, double low0, double low1, double high0, double high1, double radius,
                       int c00, int c10, int c11, int c01) {
        dome(a0, low0, radius, c00); dome(a1, low1, radius, c10);
        dome(a1, high1, radius, c11); dome(a0, high0, radius, c01);
    }

    /** A faint wash of the upper colour over the whole sky. */
    private void backdrop(int color, double strength, double radius) {
        for (int band = 0; band < 6; band++) {
            double e0 = 8 + band * 13.6, e1 = 8 + (band + 1) * 13.6;
            int c0 = argb(color, strength * 0.13 * band / 6), c1 = argb(color, strength * 0.13 * (band + 1) / 6);
            for (int i = 0; i < 24; i++) {
                double a0 = i * TAU / 24, a1 = (i + 1) * TAU / 24;
                strip(a0, a1, e0, e0, e1, e1, radius, c0, c0, c1, c1);
            }
        }
    }

    // ---------------------------------------------------------------- classic curtains

    private void classic() {
        int[] tones = palette(sky);
        int low = tones[0], high = tones[1];
        double strength = strength(sky), speed = sky.num("speed"), radius = radius(), lift = sky.num("lift");
        backdrop(high, strength, radius * 1.02);
        int segments = 96;
        double[] elevation = {26, 39, 52};
        for (int ribbon = 0; ribbon < 3; ribbon++) {
            double[] previous = curtain(0, ribbon, elevation[ribbon] + lift, speed);
            for (int i = 1; i <= segments; i++) {
                double a0 = (i - 1) * TAU / segments, a1 = i * TAU / segments;
                double[] next = curtain(a1, ribbon, elevation[ribbon] + lift, speed);
                int body0 = mix(low, high, 0.5 + 0.5 * Math.sin(a0 * 2 + time * speed * 0.15 + ribbon));
                int body1 = mix(low, high, 0.5 + 0.5 * Math.sin(a1 * 2 + time * speed * 0.15 + ribbon));
                double bright0 = strength * 0.75 * previous[2], bright1 = strength * 0.75 * next[2];
                // Soft lower hem.
                strip(a0, a1, previous[0] - 2.5, next[0] - 2.5, previous[0], next[0], radius,
                        argb(low, 0), argb(low, 0), argb(low, bright1), argb(low, bright0));
                // Long fading tail towards the zenith.
                strip(a0, a1, previous[0], next[0], previous[0] + previous[1], next[0] + next[1], radius,
                        argb(low, bright0), argb(low, bright1), argb(body1, 0), argb(body0, 0));
                previous = next;
            }
        }
    }

    /** {lower edge in degrees, height in degrees, brightness 0..1} at one compass angle. */
    private double[] curtain(double a, int ribbon, double base, double speed) {
        double t = time * speed;
        double lower = base + 6 * Math.sin(3 * a + t * 0.12 + ribbon * 2) + 3 * Math.sin(7 * a - t * 0.2 + ribbon);
        double height = 15 + 6 * Math.sin(5 * a + t * 0.25 + ribbon);
        double patch = 0.5 + 0.55 * Math.sin(a * (ribbon + 2) + t * 0.07 + ribbon * 1.7);
        double fold = 0.72 + 0.28 * Math.sin(23 * a + t * 0.9 + 3 * Math.sin(4 * a - t * 0.1));
        return new double[]{lower, height, clamp(patch) * fold};
    }

    // ---------------------------------------------------------------- remastered curtains

    private static final int COLUMNS = 180;
    /** Height up the curtain, and brightness there. */
    private static final double[] ROW_AT = {-0.12, 0.0, 0.18, 0.48, 1.0};
    private static final double[] ROW_GLOW = {0.0, 1.0, 0.62, 0.28, 0.0};

    /** Noise sampled around a circle, so the curtain has no seam. */
    private static double around(double a, double detail, double drift, int salt) {
        return noise(Math.cos(a) * detail + drift + salt * 19.7, Math.sin(a) * detail - drift * 0.6 + salt * 7.3);
    }

    /**
     * Curtains with uneven folds, fine upright rays, a pale bright hem and waves of light that travel
     * along them.
     */
    private void remastered() {
        int[] tones = palette(sky);
        int low = tones[0], high = tones[1], hem = mix(low, 0xFFFFFF, 0.45);
        double strength = strength(sky), radius = radius(), lift = sky.num("lift");
        double t = time * sky.num("speed");
        backdrop(high, strength * 0.7, radius * 1.02);
        double[][] previous = new double[2][ROW_AT.length];
        for (int ribbon = 0; ribbon < 4; ribbon++) {
            double base = 17 + ribbon * 12.5 + lift;
            for (int i = 0; i <= COLUMNS; i++) {
                double a = (i % COLUMNS) * TAU / COLUMNS;
                double lower = base + 17 * (around(a, 1.6, t * 0.035, ribbon) - 0.5)
                        + 5 * (around(a, 5.5, t * 0.08, ribbon + 4) - 0.5);
                double height = 9 + 22 * around(a, 3.2, t * 0.05, ribbon + 9);
                double patch = clamp((around(a, 2.1, t * 0.045, ribbon + 13) - 0.34) * 3.2);
                double fine = around(a, 34, t * 0.45, ribbon + 21);
                double ray = 0.3 + 0.7 * fine * fine * 1.5;
                double wave = 0.82 + 0.18 * Math.sin(a * 9 - t * 1.7 + ribbon * 2.1);
                double bright = strength * clamp(patch * ray * wave) * (1 - ribbon * 0.13);
                double[] elevation = new double[ROW_AT.length];
                double[] alpha = new double[ROW_AT.length];
                for (int row = 0; row < ROW_AT.length; row++) {
                    // Rays reach higher where they are brighter.
                    elevation[row] = lower + ROW_AT[row] * height * (0.75 + 0.5 * fine);
                    alpha[row] = bright * ROW_GLOW[row] * 0.95;
                }
                if (i > 0) {
                    double a0 = (i - 1) * TAU / COLUMNS, a1 = i * TAU / COLUMNS;
                    for (int row = 0; row + 1 < ROW_AT.length; row++)
                        strip(a0, a1, previous[0][row], elevation[row], previous[0][row + 1], elevation[row + 1],
                                radius * (1 - ribbon * 0.004),
                                argb(tone(row, hem, low, high), previous[1][row]), argb(tone(row, hem, low, high), alpha[row]),
                                argb(tone(row + 1, hem, low, high), alpha[row + 1]),
                                argb(tone(row + 1, hem, low, high), previous[1][row + 1]));
                }
                previous[0] = elevation;
                previous[1] = alpha;
            }
        }
    }

    private static int tone(int row, int hem, int low, int high) {
        return row <= 1 ? hem : row == 2 ? low : row == 3 ? mix(low, high, 0.65) : high;
    }

    // ---------------------------------------------------------------- pillars

    /** Separate upright shafts of light standing around the horizon. */
    private void pillars() {
        int[] tones = palette(pillars);
        double strength = strength(pillars), radius = radius() * 0.99, t = time * pillars.num("speed");
        int count = (int) pillars.num("amount");
        for (int i = 0; i < count; i++) {
            double a = (i + 0.75 * BodyEffects.hash(i, 71)) * TAU / count + t * 0.006;
            double breathe = clamp(0.5 + 0.7 * Math.sin(t * (0.18 + 0.22 * BodyEffects.hash(i, 72)) + i * 2.4));
            double bright = strength * 0.5 * breathe;
            if (bright < 0.004) continue;
            double width = (0.03 + 0.075 * BodyEffects.hash(i, 73)) * (0.8 + 0.2 * Math.sin(t * 0.4 + i));
            double foot = 8 + 16 * BodyEffects.hash(i, 74), top = foot + 22 + 38 * BodyEffects.hash(i, 75) * (0.6 + 0.4 * breathe);
            double mid = foot + (top - foot) * 0.22;
            // Each side fades to nothing, so a shaft has no hard edge.
            // Lower and upper halves, each split into a left and a right side.
            int none = argb(tones[0], 0), core = argb(tones[0], bright), tip = argb(tones[1], 0);
            strip(a - width, a, foot, foot, mid, mid, radius, none, none, core, none);
            strip(a, a + width, foot, foot, mid, mid, radius, none, none, none, core);
            strip(a - width, a, mid, mid, top, top, radius, none, core, tip, tip);
            strip(a, a + width, mid, mid, top, top, radius, core, none, tip, tip);
            // A thinner, brighter heart.
            double thin = width * 0.3, high1 = foot + (top - foot) * 0.75;
            strip(a - thin, a, foot, foot, mid, mid, radius, none, none, core, none);
            strip(a, a + thin, foot, foot, mid, mid, radius, none, none, none, core);
            strip(a - thin, a, mid, mid, high1, high1, radius, none, core, tip, tip);
            strip(a, a + thin, mid, mid, high1, high1, radius, core, none, tip, tip);
        }
    }

    // ---------------------------------------------------------------- corona

    /** Rays that spread out from a point almost overhead. */
    private void corona() {
        int[] tones = palette(corona);
        double strength = strength(corona), radius = radius() * 0.98, t = time * corona.num("speed");
        double reach = corona.num("reach");
        int rays = 72;
        double[] before = null;
        for (int i = 0; i <= rays; i++) {
            double a = (i % rays) * TAU / rays;
            double fine = around(a, 7, t * 0.22, 31), broad = around(a, 1.7, t * 0.06, 37);
            double bright = strength * clamp((broad - 0.25) * 2.2) * (0.25 + 0.75 * fine);
            double inner = 86 - 7 * around(a, 2.6, t * 0.09, 41);
            double[] ray = {inner, inner - reach * (0.45 + 0.75 * fine), bright, a + t * 0.012};
            if (before != null) {
                double a0 = before[3], a1 = i == rays ? ray[3] + TAU : ray[3];
                double m0 = before[0] + (before[1] - before[0]) * 0.3, m1 = ray[0] + (ray[1] - ray[0]) * 0.3;
                int core0 = argb(tones[0], before[2] * 0.8), core1 = argb(tones[0], ray[2] * 0.8);
                // Written from the outer, lower end upwards so the faces point at the viewer.
                strip(a0, a1, m0, m1, before[0], ray[0], radius,
                        core0, core1, argb(tones[0], 0), argb(tones[0], 0));
                strip(a0, a1, before[1], ray[1], m0, m1, radius,
                        argb(tones[1], 0), argb(tones[1], 0), core1, core0);
            }
            before = ray;
        }
    }
}

/** Rainbow, Milky Way and Sky Planet: decoration far out in the sky. */
final class Wonders {
    private static final double TAU = Math.PI * 2;
    private final Nexora nx;
    private final Quads q;
    private final Module rainbow, milky, planet;
    private WorldView view;
    private double time;

    Wonders(Nexora nx, Quads q) {
        this.nx = nx; this.q = q;
        rainbow = nx.modules.get("rainbow"); milky = nx.modules.get("milky_way"); planet = nx.modules.get("sky_planet");
    }

    boolean any() { return rainbow.enabled || milky.enabled || planet.enabled; }

    private double night() {
        double day = SkyMath.dayFactor(SkyMath.celestialAngle(view.timeOfDay, view.partial));
        return clamp((0.75 - day) / 0.6);
    }

    void render(WorldView v, double seconds) {
        view = v; time = seconds;
        if (milky.enabled) milkyWay();
        if (planet.enabled) planet();
        if (rainbow.enabled) rainbow();
    }

    // ---------------------------------------------------------------- rainbow

    private static final int[] SPECTRUM = {0xFF3B3B, 0xFF9A3B, 0xFFE23B, 0x4BE05A, 0x3BC8FF, 0x4B5BFF, 0xA24BFF};

    private void rainbow() {
        double angle = SkyMath.celestialAngle(view.timeOfDay, view.partial) * TAU;
        double sx = -Math.sin(angle), sy = Math.cos(angle);
        if (sy < 0.04) return;
        double seen = clamp((sy - 0.04) * 8);
        if (rainbow.on("low_sun")) seen *= 1 - clamp((sy - 0.55) / 0.25);
        if (seen <= 0.01) return;
        double d = WorldScene.skyRadius(view) * 0.95, wide = 0.0105 * rainbow.num("width");
        double strength = rainbow.num("intensity") * seen;
        bow(-sx, -sy, d, 0.733, wide, strength * 0.55, false);
        if (rainbow.on("second")) bow(-sx, -sy, d, 0.89, wide * 1.5, strength * 0.2, true);
    }

    /** One bow of seven bands around the point opposite the sun, which is (ax, ay, 0). */
    private void bow(double ax, double ay, double d, double radius, double wide, double alpha, boolean flipped) {
        int segments = 96;
        double wx = ay, wy = -ax;
        for (int band = 0; band < 7; band++) {
            int color = SPECTRUM[flipped ? 6 - band : band];
            double outer = radius + (3 - band) * wide, inner = outer - wide;
            for (int i = 0; i < segments; i++) {
                double a = i * TAU / segments, b = (i + 1) * TAU / segments;
                double[] p0 = bowPoint(ax, ay, wx, wy, a, outer, d), p1 = bowPoint(ax, ay, wx, wy, b, outer, d);
                double[] p2 = bowPoint(ax, ay, wx, wy, b, inner, d), p3 = bowPoint(ax, ay, wx, wy, a, inner, d);
                double fa = Math.min(horizon(p0[1], d), horizon(p3[1], d)), fb = Math.min(horizon(p1[1], d), horizon(p2[1], d));
                if (fa <= 0 && fb <= 0) continue;
                q.corner(p0[0], p0[1], p0[2], argb(color, alpha * fa)); q.corner(p1[0], p1[1], p1[2], argb(color, alpha * fb));
                q.corner(p2[0], p2[1], p2[2], argb(color, alpha * fb)); q.corner(p3[0], p3[1], p3[2], argb(color, alpha * fa));
            }
        }
    }

    private static double[] bowPoint(double ax, double ay, double wx, double wy, double phi, double r, double d) {
        double along = Math.cos(r), across = Math.sin(r), c = Math.cos(phi), s = Math.sin(phi);
        return new double[]{(ax * along + wx * s * across) * d, (ay * along + wy * s * across) * d, c * across * d};
    }

    /** The bow fades out just above the horizon instead of ending in a hard line. */
    private static double horizon(double y, double d) { return clamp((y / d + 0.01) / 0.06); }

    // ---------------------------------------------------------------- milky way

    private void milkyWay() {
        double fade = clamp((night() - 0.2) / 0.8);
        if (fade <= 0.02) return;
        double d = WorldScene.skyRadius(view) * 0.97, tilt = milky.num("tilt") * 1.3;
        double turn = time * 0.002, ct = Math.cos(tilt), st = Math.sin(tilt), cy = Math.cos(turn), sy = Math.sin(turn);
        int one = milky.color("color", nx.prefs.accentColor()) & 0xFFFFFF;
        int two = milky.on("two_tone") ? milky.color("color2", nx.prefs.accentColor()) & 0xFFFFFF : mix(one, 0xFFFFFF, 0.5);
        double dense = milky.num("density"), bright = milky.num("brightness") * fade;
        int clouds = (int) (44 * dense);
        for (int i = 0; i < clouds; i++) {
            double a = i * TAU / clouds, b = (hash(i, 301) - 0.5) * 0.2;
            double[] p = band(a, b, ct, st, cy, sy, d);
            if (p[1] < -0.02 * d) continue;
            // Brightest towards one side of the band, like the galaxy's own core.
            double core = 0.5 + 0.5 * Math.sin(a * 1.0 + 0.8);
            double alpha = bright * (0.07 + 0.12 * core * core) * clamp((p[1] / d + 0.02) / 0.1);
            q.glow(p[0], p[1], p[2], d * (0.07 + 0.05 * hash(i, 302)), argb(mix(one, two, hash(i, 303)), alpha));
        }
        int specks = (int) (240 * dense);
        for (int i = 0; i < specks; i++) {
            double a = hash(i, 311) * TAU, b = (hash(i, 312) + hash(i, 313) + hash(i, 314) - 1.5) * 0.13;
            double[] p = band(a, b, ct, st, cy, sy, d);
            if (p[1] < -0.02 * d) continue;
            double twinkle = 0.6 + 0.4 * Math.sin(time * (0.8 + hash(i, 315)) + i);
            q.sparkle(p[0], p[1], p[2], d * 0.0032 * (0.5 + hash(i, 316)),
                    argb(mix(0xFFFFFF, hash(i, 317) > 0.5 ? one : two, 0.35), bright * twinkle * (0.35 + 0.65 * hash(i, 318))));
        }
    }

    /** A point on the band: along the great circle by a, and sideways off it by b, turned with the sky. */
    private static double[] band(double a, double b, double ct, double st, double cy, double sy, double d) {
        double ca = Math.cos(a), sa = Math.sin(a), cb = Math.cos(b), sb = Math.sin(b);
        double ex = ca, ey = sa * ct, ez = sa * st, nxx = 0, ny = -st, nz = ct;
        double x = ex * cb + nxx * sb, y = ey * cb + ny * sb, z = ez * cb + nz * sb;
        return new double[]{(x * cy - z * sy) * d, y * d, (x * sy + z * cy) * d};
    }

    private static double hash(int i, int salt) { return BodyEffects.hash(i, salt); }

    // ---------------------------------------------------------------- planet

    /** {main, shade, ring (0 for none)} for each planet. */
    private static int[] planetColors(String style) {
        switch (style) {
            case "Blue world": return new int[]{0x3E7FD8, 0x0F2A5C, 0};
            case "Red world": return new int[]{0xC45A3A, 0x45160F, 0};
            case "Violet giant": return new int[]{0x9A6BE0, 0x2B1A59, 0xCDB8FF};
            case "Ice world": return new int[]{0xBFE6F2, 0x4A7890, 0};
            default: return new int[]{0xD9A86C, 0x6A4628, 0xE8D3A8};
        }
    }

    private void planet() {
        double seen = planet.on("day") ? 0.28 + 0.72 * clamp((night() - 0.1) / 0.9) : clamp((night() - 0.2) / 0.8);
        if (seen <= 0.02) return;
        int[] colors = planetColors(planet.pick("style"));
        int main = colors[0], shade = colors[1], ring = colors[2];
        if (planet.on("own")) {
            main = planet.color("color", nx.prefs.accentColor()) & 0xFFFFFF;
            shade = mix(main, 0x000000, 0.7);
        }
        double d = WorldScene.skyRadius(view) * 0.92, h = planet.num("height"), flat = Math.sqrt(1 - h * h);
        double az = Math.toRadians(planet.num("direction"));
        double x = Math.cos(az) * flat * d, y = h * d, z = Math.sin(az) * flat * d, r = d * 0.075 * planet.num("size");
        q.glow(x, y, z, r * 2.2, argb(main, seen * 0.22));
        if (ring != 0) ringHalf(x, y, z, r, ring, seen, true);
        // A lit sphere: bright where the light falls, darker towards the far rim.
        double[] light = q.onFace(x, y, z, -r * 0.34, r * 0.3);
        int core = argb(mix(main, 0xFFFFFF, 0.25), seen);
        int sides = 40;
        for (int i = 0; i < sides; i++) {
            double a = i * TAU / sides, b = (i + 1) * TAU / sides;
            double[] pa = q.onFace(x, y, z, Math.cos(a) * r, Math.sin(a) * r), pb = q.onFace(x, y, z, Math.cos(b) * r, Math.sin(b) * r);
            // The rim is brighter on the side the light comes from.
            double litA = clamp(0.5 + 0.5 * (-0.75 * Math.cos(a) + 0.66 * Math.sin(a))), litB = clamp(0.5 + 0.5 * (-0.75 * Math.cos(b) + 0.66 * Math.sin(b)));
            q.corner(light[0], light[1], light[2], core);
            q.corner(light[0], light[1], light[2], core);
            q.corner(pb[0], pb[1], pb[2], argb(mix(shade, main, 0.2 + 0.8 * litB), seen));
            q.corner(pa[0], pa[1], pa[2], argb(mix(shade, main, 0.2 + 0.8 * litA), seen));
        }
        // Soft stripes of cloud, cut to the round outline.
        double[] heights = {-0.6, -0.28, 0.06, 0.4, 0.68};
        for (int i = 0; i < heights.length; i++) {
            double hh = heights[i] + 0.04 * Math.sin(time * 0.05 + i), tall = 0.075 + 0.02 * (i % 2);
            double wideLow = Math.sqrt(Math.max(0, 1 - (hh - tall) * (hh - tall))) * r * 0.985;
            double wideHigh = Math.sqrt(Math.max(0, 1 - (hh + tall) * (hh + tall))) * r * 0.985;
            int stripe = argb(i % 2 == 0 ? mix(main, shade, 0.55) : mix(main, 0xFFFFFF, 0.3), seen * 0.45);
            double[] a = q.onFace(x, y, z, -wideLow, (hh - tall) * r), b = q.onFace(x, y, z, wideLow, (hh - tall) * r);
            double[] c = q.onFace(x, y, z, wideHigh, (hh + tall) * r), e = q.onFace(x, y, z, -wideHigh, (hh + tall) * r);
            q.corner(a[0], a[1], a[2], stripe); q.corner(b[0], b[1], b[2], stripe);
            q.corner(c[0], c[1], c[2], stripe); q.corner(e[0], e[1], e[2], stripe);
        }
        if (ring != 0) ringHalf(x, y, z, r, ring, seen, false);
    }

    /** The back or front half of the ring, seen at a slant. */
    private void ringHalf(double x, double y, double z, double r, int color, double seen, boolean back) {
        double tilt = 0.4, ct = Math.cos(tilt), st = Math.sin(tilt), squash = 0.28;
        int steps = 36;
        double[][] radii = {{1.35, 1.62}, {1.7, 2.0}};
        for (int band = 0; band < radii.length; band++) {
            int shade = mix(color, 0x000000, band == 0 ? 0.1 : 0.35);
            for (int i = 0; i < steps; i++) {
                double a = (back ? 0 : Math.PI) + i * Math.PI / steps, b = a + Math.PI / steps;
                double[] p0 = ringPoint(x, y, z, r * radii[band][0], a, ct, st, squash), p1 = ringPoint(x, y, z, r * radii[band][0], b, ct, st, squash);
                double[] p2 = ringPoint(x, y, z, r * radii[band][1], b, ct, st, squash), p3 = ringPoint(x, y, z, r * radii[band][1], a, ct, st, squash);
                int c = argb(shade, seen * 0.62);
                q.corner(p0[0], p0[1], p0[2], c); q.corner(p1[0], p1[1], p1[2], c);
                q.corner(p2[0], p2[1], p2[2], c); q.corner(p3[0], p3[1], p3[2], c);
            }
        }
    }

    private double[] ringPoint(double x, double y, double z, double r, double t, double ct, double st, double squash) {
        double across = Math.cos(t) * r * ct - Math.sin(t) * r * squash * st;
        double up = Math.cos(t) * r * st + Math.sin(t) * r * squash * ct;
        return q.onFace(x, y, z, across, up);
    }
}
