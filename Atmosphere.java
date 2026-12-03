package dev.nexora.core.fx;

import static dev.nexora.core.fx.Quads.argb;
import static dev.nexora.core.fx.Quads.clamp;
import static dev.nexora.core.fx.Quads.mix;
import static dev.nexora.core.fx.Quads.noise;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;

/** Mist, fireflies, falling petals, and the extra stars and meteors in the sky. */
final class Atmosphere {
    private static final double TAU = Math.PI * 2;
    private final Nexora nx;
    private final Quads q;
    final Module mist, stars, meteors, fireflies, petals, motes, bubbles;
    private WorldView view;
    private double time, ground;

    Atmosphere(Nexora nx, Quads q) {
        this.nx = nx; this.q = q;
        mist = nx.modules.get("mist"); stars = nx.modules.get("starfield"); meteors = nx.modules.get("shooting_stars");
        fireflies = nx.modules.get("fireflies"); petals = nx.modules.get("petals");
        motes = nx.modules.get("dust_motes"); bubbles = nx.modules.get("bubbles");
    }

    private int rgb(Module m, String setting) { return m.color(setting, nx.prefs.accentColor()) & 0xFFFFFF; }

    private static double hash(int i, int salt) { return BodyEffects.hash(i, salt); }

    private static double wrap(double v, double span) { return v - Math.floor(v / span + 0.5) * span; }

    private static double smooth(double v) {
        double t = clamp(v);
        return t * t * (3 - 2 * t);
    }

    /** How dark the sky is: 1 at night, 0.15 in full daylight. */
    private double night() {
        double day = SkyMath.dayFactor(SkyMath.celestialAngle(view.timeOfDay, view.partial));
        return 1 - 0.85 * clamp((day - 0.2) / 0.8);
    }

    // ---------------------------------------------------------------- the sky

    /** Things far away, drawn before anything closer. */
    void sky(WorldView v, double seconds) {
        view = v; time = seconds;
        if (stars.enabled) stars();
        if (meteors.enabled) meteors();
    }

    private void stars() {
        double radius = WorldScene.skyRadius(view) * 1.05;
        double fade = stars.on("night") ? clamp((night() - 0.3) / 0.7) : 1;
        if (fade <= 0) return;
        int count = (int) stars.num("amount"), color = rgb(stars, "color");
        double bigness = stars.num("size"), flicker = stars.num("twinkle") * 0.5;
        boolean mixed = stars.on("mixed");
        double turn = time * 0.002, cos = Math.cos(turn), sin = Math.sin(turn);
        for (int i = 0; i < count; i++) {
            double up = 0.06 + 0.94 * hash(i, 81), flat = Math.sqrt(1 - up * up), a = hash(i, 82) * TAU;
            double ux = Math.cos(a) * flat, uz = Math.sin(a) * flat;
            double x = (ux * cos - uz * sin) * radius, y = up * radius, z = (ux * sin + uz * cos) * radius;
            double twinkle = 1 - flicker + flicker * Math.sin(time * (1 + 2.5 * hash(i, 83)) + i);
            double size = radius * bigness * (0.0018 + 0.0032 * hash(i, 84) * hash(i, 85));
            int shade = i % 7 == 0 ? mix(color, 0x9DBBFF, 0.7) : color;
            if (mixed) shade = STAR_TONES[(int) (hash(i, 86) * STAR_TONES.length)];
            q.sparkle(x, y, z, size, argb(shade, fade * twinkle));
        }
    }

    private static final int[] STAR_TONES = {0xFFFFFF, 0xFFFFFF, 0x9DBBFF, 0xC7B3FF, 0xFFE6B0, 0xFFB9A8, 0xA8FFF0};

    private void meteors() {
        double radius = WorldScene.skyRadius(view);
        double visible = night();
        int color = rgb(meteors, "color");
        double gap = 6 / meteors.num("frequency"), thick = meteors.num("size"), drawn = 0.22 * meteors.num("length");
        // Three staggered lanes, each starting one meteor per period.
        for (int lane = 0; lane < 3; lane++) {
            double shifted = time / (gap * 3) + lane / 3.0;
            int number = (int) Math.floor(shifted);
            double age = (shifted - number) * gap * 3;
            int seed = number * 3 + lane;
            double length = 0.8 + 0.6 * hash(seed, 91);
            if (age > length) continue;
            double t = age / length;
            double azimuth = hash(seed, 92) * TAU, elevation = Math.toRadians(32 + 40 * hash(seed, 93));
            double sideways = (hash(seed, 94) < 0.5 ? -1 : 1) * (0.35 + 0.35 * hash(seed, 95));
            double falling = -(0.18 + 0.22 * hash(seed, 96));
            double alpha = visible * Math.sin(Math.PI * t);
            double[] head = meteorAt(azimuth + sideways * t, elevation + falling * t, radius);
            double back = Math.max(0, t - drawn);
            double[] tail = meteorAt(azimuth + sideways * back, elevation + falling * back, radius);
            q.streak(tail[0], tail[1], tail[2], head[0], head[1], head[2], radius * 0.0016 * thick, color, 0, alpha);
            q.glow(head[0], head[1], head[2], radius * 0.008 * thick, argb(mix(color, 0xFFFFFF, 0.5), alpha));
        }
    }

    private static double[] meteorAt(double azimuth, double elevation, double radius) {
        double flat = Math.cos(elevation) * radius;
        return new double[]{Math.cos(azimuth) * flat, Math.sin(elevation) * radius, Math.sin(azimuth) * flat};
    }

    // ---------------------------------------------------------------- mist

    private static final double CELL = 1.4;
    private double[] sheetY = new double[0], sheetA = new double[0];

    /**
     * Mist made of patchy sheets near the ground, shaped by drifting noise, plus soft ragged puffs so it
     * also has body when seen from eye level. Everything is anchored in the world, so you walk through it.
     */
    void mist(WorldView v, double seconds, double groundHeight) {
        view = v; time = seconds; ground = groundHeight;
        double strength = mist.num("intensity"), height = mist.num("blocks"), reach = mist.num("radius");
        double drift = time * mist.num("speed");
        int color = mix(0, rgb(mist, "haze_color"), 0.3 + 0.7 * view.ambient);
        sheets(strength, height, reach, drift, color);
        puffs(strength, height, reach, drift, color);
    }

    /** How thick the mist is above a point in the world: 0 in the gaps, 1 in the middle of a bank. */
    static double density(double wx, double wz, double drift, int layer) {
        double bank = noise(wx * 0.085 + drift * 0.07 + layer * 13.1, wz * 0.085 + drift * 0.025 + layer * 5.7);
        double curl = noise(wx * 0.27 - drift * 0.11 + layer * 3.3, wz * 0.27 + drift * 0.09 - layer * 9.2);
        return smooth((bank * 0.68 + curl * 0.32 - 0.34) / 0.36);
    }

    private void sheets(double strength, double height, double reach, double drift, int color) {
        int layers = 4;
        int half = (int) Math.ceil(reach / CELL), side = half * 2 + 1;
        if (sheetY.length < side * side) { sheetY = new double[side * side]; sheetA = new double[side * side]; }
        // Grid points stay on whole cells of the world, so the pattern does not swim as you move.
        double startX = (Math.floor(view.x / CELL) - half) * CELL, startZ = (Math.floor(view.z / CELL) - half) * CELL;
        // Lowest first, so each sheet blends over the one under it.
        for (int layer = 0; layer < layers; layer++) {
            // The flat sheets stay low; the puffs give the mist its height.
            double rise = Math.min(height, 3) * 0.3 * layer / (layers - 1);
            double floor = ground - view.y + 0.14 + 0.03 * layer, level = floor + rise + 0.08;
            double weight = strength * (0.46 - 0.07 * layer);
            for (int i = 0; i < side; i++) {
                for (int j = 0; j < side; j++) {
                    double wx = startX + i * CELL, wz = startZ + j * CELL;
                    double x = wx - view.x, z = wz - view.z;
                    double dense = density(wx, wz, drift, layer);
                    // Gentle swells that never dip into the ground.
                    double y = Math.max(floor, level + (noise(wx * 0.14 + layer * 31, wz * 0.14 - drift * 0.13) - 0.5)
                            * (0.18 + 0.22 * layer));
                    double edge = 1 - smooth((Math.sqrt(x * x + z * z) - reach * 0.6) / (reach * 0.4));
                    sheetY[i * side + j] = y;
                    // A sheet seen edge-on would show up as a hard line, so it fades as the view flattens.
                    double across = Math.hypot(x - q.camX, z - q.camZ);
                    double steep = smooth(Math.abs(y - q.camY) / Math.max(0.5, across) / 0.16);
                    sheetA[i * side + j] = weight * dense * edge * steep * clear(x, y, z);
                }
            }
            for (int i = 0; i + 1 < side; i++) {
                double x0 = startX + i * CELL - view.x, x1 = x0 + CELL;
                for (int j = 0; j + 1 < side; j++) {
                    double z0 = startZ + j * CELL - view.z, z1 = z0 + CELL;
                    int a = i * side + j, b = a + side;
                    if (sheetA[a] + sheetA[b] + sheetA[b + 1] + sheetA[a + 1] < 0.012) continue;
                    q.point(0, x0, sheetY[a], z0, argb(color, sheetA[a]));
                    q.point(1, x1, sheetY[b], z0, argb(color, sheetA[b]));
                    q.point(2, x1, sheetY[b + 1], z1, argb(color, sheetA[b + 1]));
                    q.point(3, x0, sheetY[a + 1], z1, argb(color, sheetA[a + 1]));
                    q.turnToViewer();
                }
            }
        }
    }

    /** Mist thins out close to the camera, so it never becomes a flat film over the screen. */
    private double clear(double x, double y, double z) {
        double dx = x - q.camX, dy = y - q.camY, dz = z - q.camZ;
        return smooth((Math.sqrt(dx * dx + dy * dy + dz * dz) - 1.2) / 5);
    }

    private static final int PUFFS = 90;
    private final double[][] puff = new double[PUFFS][6];

    private void puffs(double strength, double height, double reach, double drift, int color) {
        int count = 0;
        for (int i = 0; i < PUFFS; i++) {
            double x = wrap(hash(i, 101) * reach * 2 + drift * (0.25 + 0.2 * hash(i, 102)) - view.x, reach * 2);
            double z = wrap(hash(i, 103) * reach * 2 + drift * 0.12 - view.z, reach * 2);
            double y = ground - view.y + 0.3 + hash(i, 104) * hash(i, 106) * height * 0.8 + 0.15 * Math.sin(time * 0.3 + i);
            double edge = 1 - smooth((Math.max(Math.abs(x), Math.abs(z)) - reach * 0.7) / (reach * 0.3));
            double alpha = strength * 0.5 * edge * clear(x, y, z);
            if (alpha < 0.008) continue;
            double dx = x - q.camX, dy = y - q.camY, dz = z - q.camZ;
            double[] p = puff[count++];
            p[0] = x; p[1] = y; p[2] = z; p[3] = alpha; p[4] = dx * dx + dy * dy + dz * dz + i * 1e-7; p[5] = i;
        }
        // Far ones first.
        java.util.Arrays.sort(puff, 0, count, (a, b) -> Double.compare(b[4], a[4]));
        for (int i = 0; i < count; i++) {
            double[] p = puff[i];
            double wide = 2.4 + 2.2 * hash((int) p[5], 105);
            q.cloud(p[0], p[1], p[2], wide, Math.max(0.6, height * 0.34), color, p[3],
                    (p[0] + view.x) * 0.31 - drift * 0.17, (p[2] + view.z) * 0.31);
        }
    }

    // ---------------------------------------------------------------- fireflies and petals

    /** Small things close by, drawn over the mist. */
    void close(WorldView v, double seconds, double groundHeight) {
        view = v; time = seconds; ground = groundHeight;
        if (fireflies.enabled) fireflies();
        if (petals.enabled) petals();
        if (motes.enabled) dustMotes();
        if (bubbles.enabled) bubbles();
    }

    private void dustMotes() {
        double deep = motes.on("deep") ? 1 + clamp((56 - view.y) / 40) : 1;
        int count = (int) (motes.num("amount") * deep), one = rgb(motes, "color"), two = motes.on("two_tone") ? rgb(motes, "color2") : one;
        double reach = 7, big = motes.num("size"), speed = motes.num("speed");
        for (int i = 0; i < count; i++) {
            double x = wrap(hash(i, 131) * reach * 2 + Math.sin(time * 0.23 * speed + i * 1.7) * 0.9 - view.x, reach * 2);
            double z = wrap(hash(i, 132) * reach * 2 + Math.cos(time * 0.19 * speed + i * 2.3) * 0.9 - view.z, reach * 2);
            double drift = hash(i, 134) - 0.35;
            double y = ((hash(i, 133) * 4.4 + Math.sin(time * 0.5 * speed + i * 1.3) * 0.35 + time * speed * 0.04 * drift) % 4.4 + 4.4) % 4.4 - 2.2;
            double edge = clamp((reach - Math.max(Math.abs(x), Math.abs(z))) / 2.5);
            double twinkle = 0.45 + 0.55 * Math.sin(time * (0.6 + hash(i, 135)) + i * 3.7);
            double alpha = clamp(twinkle) * edge * q.near(x, y, z) * 0.8;
            if (alpha <= 0.01) continue;
            int color = i % 2 == 0 ? one : two;
            q.sparkle(x, y, z, 0.022 * big, argb(color, alpha));
            if (i % 6 == 0) q.glow(x, y, z, 0.06 * big, argb(color, alpha * 0.3));
        }
    }

    private static int hue(double h) {
        h = h - Math.floor(h);
        double r = clamp(Math.abs(h * 6 - 3) - 1), g = clamp(2 - Math.abs(h * 6 - 2)), b = clamp(2 - Math.abs(h * 6 - 4));
        return ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
    }

    private void bubbles() {
        int count = (int) bubbles.num("amount"), own = rgb(bubbles, "color");
        boolean shimmer = bubbles.on("rainbow");
        double reach = 8, size = bubbles.num("size"), rise = bubbles.num("speed");
        for (int i = 0; i < count; i++) {
            double f = (hash(i, 141) + time * rise * (0.05 + 0.04 * hash(i, 142))) % 1;
            double x = wrap(hash(i, 143) * reach * 2 + Math.sin(f * 11 + i) * 0.3 - view.x, reach * 2);
            double z = wrap(hash(i, 144) * reach * 2 + Math.cos(f * 9 + i * 2) * 0.3 - view.z, reach * 2);
            double y = ground - view.y + 0.1 + f * 4.5;
            double popping = f > 0.94 ? (f - 0.94) / 0.06 : 0;
            double edge = clamp((reach - Math.max(Math.abs(x), Math.abs(z))) / 2.5);
            double alpha = edge * (1 - popping) * clamp(f * 14) * q.near(x, y, z);
            if (alpha <= 0.02) continue;
            double r = (0.07 + 0.11 * hash(i, 145)) * size * (1 + popping * 0.5);
            int color = shimmer ? hue(f * 0.8 + i * 0.13 + time * 0.05) : own;
            q.halo(x, y, z, r, r * 0.3, argb(color, alpha * 0.7));
            double[] shine = q.onFace(x, y, z, -r * 0.45, r * 0.45);
            q.sparkle(shine[0], shine[1], shine[2], r * 0.22, argb(0xFFFFFF, alpha));
        }
    }

    private void fireflies() {
        int count = (int) fireflies.num("amount"), color = rgb(fireflies, "color");
        double reach = fireflies.num("radius"), big = fireflies.num("size"), wander = time * fireflies.num("speed");
        for (int i = 0; i < count; i++) {
            double x = wrap(hash(i, 111) * reach * 2 + Math.sin(wander * 0.37 + i * 1.9) * 1.1 - view.x, reach * 2);
            double z = wrap(hash(i, 112) * reach * 2 + Math.cos(wander * 0.29 + i * 2.7) * 1.1 - view.z, reach * 2);
            double y = ground - view.y + 0.4 + hash(i, 113) * 2.6 + Math.sin(wander * 0.8 + i) * 0.3;
            double blink = clamp(0.35 + 0.9 * Math.sin(wander * (0.7 + hash(i, 114)) + i * 4.1));
            double edge = clamp((reach - Math.max(Math.abs(x), Math.abs(z))) / (reach * 0.25));
            double alpha = blink * edge * q.near(x, y, z);
            if (alpha <= 0.01) continue;
            q.glow(x, y, z, 0.16 * big, argb(color, alpha * 0.45));
            q.glow(x, y, z, 0.035 * big, argb(mix(color, 0xFFFFFF, 0.55), alpha));
        }
    }

    private static final int[] BLOSSOM = {0xFFC4DA, 0xFF9FC4, 0xFFE0EC}, LEAVES = {0xD9822B, 0xB4501F, 0xD9B23A},
            EMBERS = {0xFF7A1F, 0xFFB22E, 0xFF4A1A};

    private void petals() {
        String style = petals.pick("style");
        boolean embers = style.equals("Embers"), natural = petals.on("natural");
        int[] tones = embers ? EMBERS : style.equals("Leaves") ? LEAVES : BLOSSOM;
        int own = rgb(petals, "color"), count = (int) petals.num("amount");
        double reach = 11, tall = 8, speed = petals.num("speed");
        for (int i = 0; i < count; i++) {
            double fall = (hash(i, 121) + time * speed * (0.06 + 0.05 * hash(i, 122))) % 1;
            double sway = Math.sin(time * (0.6 + hash(i, 123)) + i) * (embers ? 0.35 : 0.8);
            double x = wrap(hash(i, 124) * reach * 2 + sway - view.x, reach * 2);
            double z = wrap(hash(i, 125) * reach * 2 + sway * 0.6 - view.z, reach * 2);
            // Embers rise; everything else falls.
            double y = ground - view.y - 0.2 + tall * (embers ? fall : 1 - fall);
            double edge = clamp((reach - Math.max(Math.abs(x), Math.abs(z))) / 3);
            double alpha = edge * clamp(fall * 6) * clamp((1 - fall) * 6) * q.near(x, y, z);
            if (alpha <= 0.01) continue;
            int color = natural ? tones[i % tones.length] : own;
            if (embers) {
                q.glow(x, y, z, 0.12, argb(color, alpha * 0.45));
                q.glow(x, y, z, 0.032, argb(mix(color, 0xFFFFFF, 0.4), alpha));
                continue;
            }
            // A small flake that tumbles as it falls.
            double spin = time * (1.4 + 2 * hash(i, 126)) + i, tip = Math.sin(time * 1.1 + i * 2.2);
            double size = style.equals("Leaves") ? 0.13 : 0.095;
            double ax = Math.cos(spin) * size, az = Math.sin(spin) * size, ay = tip * size * 0.6;
            double bx = -Math.sin(spin) * size * 0.55, bz = Math.cos(spin) * size * 0.55, by = (1 - Math.abs(tip)) * size * 0.4;
            int argb = argb(color, alpha * 0.92);
            q.point(0, x + ax, y + ay, z + az, argb); q.point(1, x + bx, y + by, z + bz, argb);
            q.point(2, x - ax, y - ay, z - az, argb); q.point(3, x - bx, y - by, z - bz, argb);
            q.turnToViewer();
        }
    }
}

/**
 * Client-only rain or snow using the game's own textures, laid out the way vanilla draws weather:
 * one upright sheet per block column, never below the highest block, so it stays out of buildings.
 */
final class Precipitation {
    private final Nexora nx;
    private final Quads q;
    private final Module module;

    Precipitation(Nexora nx, Quads q) { this.nx = nx; this.q = q; module = nx.modules.get("weather"); }

    void render(WorldView view, WorldSink out) {
        if (!module.enabled || nx.effectsPaused()) return;
        boolean snow = module.pick("type").equals("Snow");
        int radius = (int) module.num("radius");
        float strength = (float) module.num("intensity");
        int bx = (int) Math.floor(view.x), by = (int) Math.floor(view.y), bz = (int) Math.floor(view.z);
        int light = (int) ((0.3f + 0.7f * view.ambient) * 255);
        int rgb = light << 16 | light << 8 | light;
        out.begin(snow ? WorldSink.SNOW : WorldSink.RAIN);
        for (int z = bz - radius; z <= bz + radius; z++) for (int x = bx - radius; x <= bx + radius; x++) {
            int dx = x - bx, dz = z - bz;
            if (dx * dx + dz * dz > radius * radius) continue;
            int top = view.rainHeight(x, z);
            int low = Math.max(top, by - radius), high = Math.max(top, by + radius);
            if (low == high) continue;
            double ox = x + 0.5 - view.x, oz = z + 0.5 - view.z;
            float far = (float) Math.min(1, Math.sqrt(ox * ox + oz * oz) / radius);
            float alpha = ((1 - far * far) * (snow ? 0.4f : 0.5f) + (snow ? 0.5f : 0.45f)) * strength;
            int argb = (int) (SkyMath.clamp(alpha) * 255) << 24 | rgb;
            // Each column gets its own fixed phase so the sheets never move in step.
            int seed = x * x * 3121 + x * 45238971 + z * z * 418711 + z * 13761;
            double phase = ((seed >>> 8) & 1023) / 1024.0;
            double scroll;
            if (snow) scroll = ((view.ticks & 511) + view.partial) / 512.0 + phase;
            else scroll = (((view.ticks + seed) & 31) + view.partial) / 32.0 * (3 + phase);
            double sway = snow ? Math.sin((view.ticks + view.partial) * 0.04 + phase * 6.283) * 0.12 : 0;
            // The sheet is turned to face the viewer.
            double len = Math.sqrt(dx * dx + dz * dz);
            double hx = len < 0.5 ? 0.5 : -dz / len * 0.5, hz = len < 0.5 ? 0 : dx / len * 0.5;
            column(ox + sway, oz, hx, hz, low, high, view.y, scroll, snow ? phase : 0, argb);
        }
        out.end();
    }

    /** Splits the sheet wherever the texture repeats, so no texture wrapping is required. */
    private void column(double x, double z, double hx, double hz, double low, double high, double eyeY,
                        double scroll, double uShift, int argb) {
        double v = low * 0.25 + scroll, end = high * 0.25 + scroll;
        while (v < end - 1e-6) {
            double tile = Math.floor(v + 1e-6), next = Math.min(end, tile + 1);
            double y0 = (v - scroll) * 4 - eyeY, y1 = (next - scroll) * 4 - eyeY;
            double v0 = Math.max(0, v - tile), v1 = next - tile;
            q.corner(x - hx, y0, z - hz, 0, v0, argb);
            q.corner(x + hx, y0, z + hz, 1, v0, argb);
            q.corner(x + hx, y1, z + hz, 1, v1, argb);
            q.corner(x - hx, y1, z - hz, 0, v1, argb);
            v = next;
        }
    }
}

/** Butterflies, wind streaks and frosty breath: small living touches close to the player. */
final class Critters {
    private static final double TAU = Math.PI * 2;
    private static final int[] WINGS = {0xFFB23A, 0x6FB7FF, 0xFF7AB6, 0xFFF06A, 0xB48CFF, 0x7EE08A};
    private final Nexora nx;
    private final Quads q;
    final Module butterflies, wind, breath;
    private WorldView view;
    private double time, ground;

    Critters(Nexora nx, Quads q) {
        this.nx = nx; this.q = q;
        butterflies = nx.modules.get("butterflies"); wind = nx.modules.get("wind_lines"); breath = nx.modules.get("breath");
    }

    boolean any() { return butterflies.enabled || wind.enabled || breath.enabled; }

    private static double hash(int i, int salt) { return BodyEffects.hash(i, salt); }

    private static double wrap(double v, double span) { return v - Math.floor(v / span + 0.5) * span; }

    private double night() {
        double day = SkyMath.dayFactor(SkyMath.celestialAngle(view.timeOfDay, view.partial));
        return 1 - 0.85 * clamp((day - 0.2) / 0.8);
    }

    void render(WorldView v, double seconds, double groundHeight) {
        view = v; time = seconds; ground = groundHeight;
        if (butterflies.enabled) butterflies();
        if (wind.enabled) wind();
        if (breath.enabled && v.bodyVisible) breath();
    }

    // ---------------------------------------------------------------- butterflies

    private void butterflies() {
        double fade = butterflies.on("night") ? 1 : clamp((0.75 - night()) / 0.35);
        if (fade <= 0.02) return;
        int count = (int) butterflies.num("amount");
        double size = butterflies.num("size"), speed = butterflies.num("speed"), reach = 8;
        for (int i = 0; i < count; i++) {
            double w1 = 0.21 * speed, w2 = 0.17 * speed, p1 = i * 1.7, p2 = i * 2.3;
            double wanderX = Math.sin(time * w1 + p1) * 3, wanderZ = Math.cos(time * w2 + p2) * 3;
            double x = wrap(hash(i, 151) * reach * 2 + wanderX - view.x, reach * 2);
            double z = wrap(hash(i, 152) * reach * 2 + wanderZ - view.z, reach * 2);
            double vx = Math.cos(time * w1 + p1) * w1 * 3, vz = -Math.sin(time * w2 + p2) * w2 * 3;
            double speedNow = Math.sqrt(vx * vx + vz * vz);
            double hx = speedNow < 1e-4 ? 1 : vx / speedNow, hz = speedNow < 1e-4 ? 0 : vz / speedNow;
            double y = ground - view.y + 0.7 + 1.1 * hash(i, 153) + 0.35 * Math.sin(time * 2.2 * speed + i * 3);
            double edge = clamp((reach - Math.max(Math.abs(x), Math.abs(z))) / 2.5);
            double alpha = fade * edge * q.near(x, y, z);
            if (alpha <= 0.02) continue;
            int color = WINGS[i % WINGS.length];
            int inner = argb(mix(color, 0x000000, 0.35), alpha), outer = argb(color, alpha * 0.95);
            double flap = Math.sin(time * (13 + 4 * hash(i, 154)) * speed + i);
            double angle = 0.15 + 0.95 * (0.5 + 0.5 * flap), span = 0.13 * size;
            double out = Math.cos(angle) * span, up = Math.sin(angle) * span;
            double sx = -hz, sz = hx;
            for (int side = -1; side <= 1; side += 2) {
                double ox = sx * out * side, oz = sz * out * side;
                q.point(0, x + hx * 0.06 * size, y, z + hz * 0.06 * size, inner);
                q.point(1, x - hx * 0.05 * size, y, z - hz * 0.05 * size, inner);
                q.point(2, x - hx * 0.09 * size + ox, y + up, z - hz * 0.09 * size + oz, outer);
                q.point(3, x + hx * 0.1 * size + ox, y + up, z + hz * 0.1 * size + oz, outer);
                q.turnToViewer();
            }
            q.sparkle(x, y, z, 0.016 * size, argb(0x2A2A2A, alpha));
        }
    }

    // ---------------------------------------------------------------- wind lines

    private void wind() {
        int count = (int) wind.num("amount"), color = wind.color("color", nx.prefs.accentColor()) & 0xFFFFFF;
        double length = wind.num("length"), speed = wind.num("speed"), opacity = wind.num("opacity"), reach = 9;
        double angle = wind.on("shift") ? time * 0.03 + Math.sin(time * 0.11) * 0.8 : Math.toRadians(wind.num("direction"));
        double wx = Math.cos(angle), wz = Math.sin(angle);
        for (int i = 0; i < count; i++) {
            double life = 1.8 + 1.2 * hash(i, 161);
            double cycle = time * speed / life + hash(i, 162), phase = cycle - Math.floor(cycle);
            int seed = i * 37 + (int) Math.floor(cycle);
            double x0 = wrap(hash(seed, 163) * reach * 2 - view.x, reach * 2), z0 = wrap(hash(seed, 164) * reach * 2 - view.z, reach * 2);
            double y = ground - view.y + 0.3 + hash(seed, 165) * 3;
            double travel = phase * 6 * speed;
            double edge = clamp((reach - Math.max(Math.abs(x0), Math.abs(z0))) / 3);
            double alpha = Math.sin(Math.PI * phase) * opacity * edge;
            if (alpha <= 0.02) continue;
            double[] last = null;
            for (int s = 0; s <= 3; s++) {
                double t = s / 3.0, along = travel + t * length;
                double[] p = {x0 + wx * along, y + Math.sin(t * TAU + phase * 6) * 0.1 * length * 0.4, z0 + wz * along};
                if (last != null) {
                    double t0 = (s - 1) / 3.0;
                    q.streak(last[0], last[1], last[2], p[0], p[1], p[2], 0.012, color,
                            alpha * Math.sin(Math.PI * t0) * q.near(last[0], last[1], last[2]), alpha * Math.sin(Math.PI * t) * q.near(p[0], p[1], p[2]));
                }
                last = p;
            }
        }
    }

    // ---------------------------------------------------------------- frosty breath

    private void breath() {
        double cold = breath.on("cold") ? Math.max(clamp((night() - 0.5) / 0.4), nx.platform.rain()) : 1;
        if (cold <= 0.02) return;
        double period = breath.num("interval"), cycle = time % period, size = breath.num("size");
        int color = breath.color("color", nx.prefs.accentColor()) & 0xFFFFFF;
        double yaw = Math.toRadians(view.yaw), pitch = Math.toRadians(view.pitch);
        double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
        for (int k = 0; k < 5; k++) {
            double age = cycle - k * 0.12;
            if (age < 0 || age > 1.6) continue;
            double t = age / 1.6, out = 0.22 + t * 1.1;
            double x = fx * out + Math.sin(age * 3 + k) * 0.04 * t, y = fy * out - 0.2 + 0.28 * t, z = fz * out + Math.cos(age * 2.4 + k) * 0.04 * t;
            double alpha = Math.pow(1 - t, 1.5) * 0.3 * cold * Math.min(1, t * 8) * q.near(x, y, z);
            if (alpha <= 0.01) continue;
            q.glow(x, y, z, (0.05 + 0.15 * t) * size, argb(color, alpha));
        }
    }
}
