package dev.nexora.core.fx;

import static dev.nexora.core.fx.Quads.argb;
import static dev.nexora.core.fx.Quads.mix;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;

/** Draws every cosmetic that lives inside the 3D world. */
public final class WorldScene {
    private static final double TAU = Math.PI * 2;
    private final Nexora nx;
    private final WorldEffects effects;
    private final Quads q = new Quads();
    private final Weather weather;
    private final BodyEffects body;
    private final Coins coins;
    private final Module sky, rays, mist, circles, drift;
    private double ground = Double.NaN, lastTime;
    private double time;
    private WorldView view;

    public WorldScene(Nexora nx, WorldEffects effects) {
        this.nx = nx; this.effects = effects;
        weather = new Weather(nx, q);
        body = new BodyEffects(nx, effects, q);
        coins = new Coins(nx, effects, q);
        sky = nx.modules.get("sky"); rays = nx.modules.get("sun_rays"); mist = nx.modules.get("mist");
        circles = nx.modules.get("jump_circles"); drift = nx.modules.get("drift");
    }

    /** True when render() would draw anything, so platforms can skip their setup. */
    public boolean active() {
        if (nx.effectsPaused()) return false;
        for (String id : ALWAYS) if (nx.modules.get(id).enabled) return true;
        return effects.busy();
    }
    private static final String[] ALWAYS = {"sky", "sun_rays", "mist", "drift", "weather", "glow", "coins",
            "coin_crown", "coin_rain", "candles"};

    /** Quads emitted by the last render call. */
    public int quads() { return q.count; }

    public void render(WorldView v, WorldSink out) {
        q.count = 0;
        if (!active()) return;
        view = v; q.out = out;
        time = (v.ticks + v.partial) / 20.0;
        followGround(v);
        q.camX = v.cameraX; q.camY = v.cameraY; q.camZ = v.cameraZ;
        boolean anyCoins = coins.hasWork();
        // Solid things first: they write depth, so the translucent layer sorts itself around them.
        if (anyCoins) {
            out.begin(WorldSink.SOLID);
            coins.solid(v, time);
            out.end();
        }
        out.begin(WorldSink.COLOR);
        // Far to near, so blending stacks correctly.
        if (sky.enabled) sky();
        if (rays.enabled) rays();
        if (mist.enabled) mist();
        if (circles.enabled) circles();
        if (drift.enabled) drift();
        body.render(v, time);
        coins.chart(v, time);
        if (anyCoins) coins.light(v, time);
        out.end();
        weather.render(v, out);
    }

    /** Ground height that ignores jumps, so mist and shapes do not bounce with the player. */
    private void followGround(WorldView v) {
        double step = Math.max(0, Math.min(0.25, time - lastTime));
        lastTime = time;
        if (Double.isNaN(ground) || Math.abs(v.feetY - ground) > 12) ground = v.feetY;
        else if (v.onGround || Math.abs(v.feetY - ground) > 4) ground += (v.feetY - ground) * Math.min(1, step * 2.5);
    }

    private int rgb(Module m, String setting) { return m.color(setting, nx.prefs.accentColor()) & 0xFFFFFF; }

    /** Distance that stays inside the view range on both supported versions. */
    private double skyRadius() { return Math.max(48, view.renderChunks * 16 * 1.3); }

    // ---------------------------------------------------------------- sky

    private void sky() {
        int low, high;
        String preset = sky.pick("preset");
        if (preset.equals("Dusk")) { low = 0xFF7A59; high = 0x7B4DFF; }
        else if (preset.equals("Nebula")) { low = 0xB45CFF; high = 0x2E6BFF; }
        else if (preset.equals("Custom")) { low = rgb(sky, "color"); high = mix(low, 0x101A40, 0.5); }
        else { low = 0x35F2A6; high = 0x4D6DFF; }
        double day = SkyMath.dayFactor(SkyMath.celestialAngle(view.timeOfDay, view.partial));
        // Aurora is strongest at night and still visible, but fainter, by day.
        double strength = sky.num("intensity") * (1.15 - 0.6 * (day - 0.2) / 0.8);
        double speed = sky.num("speed"), radius = skyRadius();

        for (int band = 0; band < 6; band++) {
            double e0 = Math.toRadians(8 + band * 13.6), e1 = Math.toRadians(8 + (band + 1) * 13.6);
            int c0 = argb(high, strength * 0.13 * band / 6), c1 = argb(high, strength * 0.13 * (band + 1) / 6);
            for (int i = 0; i < 24; i++) {
                double a0 = i * TAU / 24, a1 = (i + 1) * TAU / 24;
                dome(a0, e0, radius * 1.02, c0); dome(a1, e0, radius * 1.02, c0);
                dome(a1, e1, radius * 1.02, c1); dome(a0, e1, radius * 1.02, c1);
            }
        }

        int segments = 96;
        double[] elevation = {26, 39, 52};
        for (int ribbon = 0; ribbon < 3; ribbon++) {
            double[] previous = curtain(0, ribbon, elevation[ribbon], speed);
            for (int i = 1; i <= segments; i++) {
                double a0 = (i - 1) * TAU / segments, a1 = i * TAU / segments;
                double[] next = curtain(a1, ribbon, elevation[ribbon], speed);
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
        return new double[]{lower, height, Math.max(0, Math.min(1, patch)) * fold};
    }

    private void strip(double a0, double a1, double low0, double low1, double high0, double high1, double radius,
                       int c00, int c10, int c11, int c01) {
        dome(a0, Math.toRadians(low0), radius, c00); dome(a1, Math.toRadians(low1), radius, c10);
        dome(a1, Math.toRadians(high1), radius, c11); dome(a0, Math.toRadians(high0), radius, c01);
    }

    private void dome(double azimuth, double elevation, double radius, int color) {
        double flat = Math.cos(elevation) * radius;
        q.corner(Math.cos(azimuth) * flat, Math.sin(elevation) * radius, Math.sin(azimuth) * flat, color);
    }

    // ---------------------------------------------------------------- sun beams

    private void rays() {
        double angle = SkyMath.celestialAngle(view.timeOfDay, view.partial) * TAU;
        // The sun travels in the east-west vertical plane.
        double dx = -Math.sin(angle), dy = Math.cos(angle);
        double visible = Math.max(0, Math.min(1, dy * 5 + 0.25));
        if (visible <= 0) return;
        double strength = rays.num("intensity") * visible;
        int color = rgb(rays, "ray_color");
        double d = skyRadius() * 0.9, sx = dx * d, sy = dy * d;
        // Two axes across the line of sight to the sun: z, and the one at right angles to both.
        double vx = -dy, vy = dx;
        for (int i = 0; i < 24; i++) {
            double a = i * TAU / 24, b = (i + 1) * TAU / 24, r = d * 0.16;
            q.corner(sx, sy, 0, argb(color, strength * 0.55)); q.corner(sx, sy, 0, argb(color, strength * 0.55));
            q.corner(sx + vx * Math.sin(b) * r, sy + vy * Math.sin(b) * r, Math.cos(b) * r, argb(color, 0));
            q.corner(sx + vx * Math.sin(a) * r, sy + vy * Math.sin(a) * r, Math.cos(a) * r, argb(color, 0));
        }
        for (int i = 0; i < 11; i++) {
            double a = i * TAU / 11 + time * 0.015 + 0.18 * Math.sin(i * 2.7);
            double length = d * (0.38 + 0.17 * Math.sin(time * 0.33 + i * 2.1));
            double wide = d * (0.028 + 0.012 * Math.sin(i * 5.3));
            double ux = vx * Math.sin(a), uy = vy * Math.sin(a), uz = Math.cos(a);
            double px = vx * Math.cos(a), py = vy * Math.cos(a), pz = -Math.sin(a);
            double narrow = wide * 0.15;
            int start = argb(color, strength * (0.4 + 0.12 * Math.sin(time * 0.5 + i)));
            q.corner(sx - px * narrow, sy - py * narrow, -pz * narrow, start);
            q.corner(sx + px * narrow, sy + py * narrow, pz * narrow, start);
            q.corner(sx + ux * length + px * wide, sy + uy * length + py * wide, uz * length + pz * wide, argb(color, 0));
            q.corner(sx + ux * length - px * wide, sy + uy * length - py * wide, uz * length - pz * wide, argb(color, 0));
        }
    }

    // ---------------------------------------------------------------- mist

    private void mist() {
        double strength = mist.num("intensity"), height = mist.num("blocks");
        int light = rgb(mist, "haze_color");
        int color = mix(0, light, 0.3 + 0.7 * view.ambient);
        double base = ground - view.y;
        double[] radii = {27, 17, 9};
        for (int layer = 0; layer < 3; layer++) {
            double radius = radii[layer];
            int segments = 40;
            for (int i = 0; i < segments; i++) {
                double a0 = i * TAU / segments, a1 = (i + 1) * TAU / segments;
                double h0 = haze(a0, layer), h1 = haze(a1, layer);
                double p0 = strength * 0.3 * (0.6 + 0.4 * h0), p1 = strength * 0.3 * (0.6 + 0.4 * h1);
                double x0 = Math.cos(a0) * radius, z0 = Math.sin(a0) * radius;
                double x1 = Math.cos(a1) * radius, z1 = Math.sin(a1) * radius;
                double mid = base + height * 0.35, top0 = base + height * (0.75 + 0.35 * h0), top1 = base + height * (0.75 + 0.35 * h1);
                q.corner(x0, base - 1, z0, argb(color, p0)); q.corner(x1, base - 1, z1, argb(color, p1));
                q.corner(x1, mid, z1, argb(color, p1 * 0.7)); q.corner(x0, mid, z0, argb(color, p0 * 0.7));
                q.corner(x0, mid, z0, argb(color, p0 * 0.7)); q.corner(x1, mid, z1, argb(color, p1 * 0.7));
                q.corner(x1, top1, z1, argb(color, 0)); q.corner(x0, top0, z0, argb(color, 0));
            }
        }
    }

    private double haze(double a, int layer) {
        return 0.5 * Math.sin(a * 3 + time * 0.14 + layer * 2.1) + 0.5 * Math.sin(a * 7 - time * 0.09 + layer);
    }

    // ---------------------------------------------------------------- jump circles

    private void circles() {
        double size = circles.num("size");
        int color = rgb(circles, "color");
        String style = circles.pick("style");
        for (WorldEffects.Circle k : effects.circles()) {
            double t = Math.min(1, (k.age + view.partial) / k.life);
            double r = 0.25 + size * (1 - (1 - t) * (1 - t)), fade = 0.95 * (1 - t * t);
            double x = k.x - view.x, y = k.y - view.y, z = k.z - view.z;
            if (style.equals("Double")) {
                q.ring(x, y, z, r, 0.1, 0, TAU, color, fade);
                q.ring(x, y, z, r * 0.6, 0.07, 0, TAU, color, fade * 0.7);
            } else if (style.equals("Ripple")) {
                for (int i = 0; i < 3; i++)
                    if (r - i * 0.3 > 0.1) q.ring(x, y, z, r - i * 0.3, 0.07, 0, TAU, color, fade * (1 - i * 0.28));
            } else if (style.equals("Arcs")) {
                for (int i = 0; i < 3; i++) q.ring(x, y, z, r, 0.13, t * 3 + i * TAU / 3, Math.PI / 2.4, color, fade);
            } else q.ring(x, y, z, r, 0.14, 0, TAU, color, fade);
        }
    }

    // ---------------------------------------------------------------- drifting shapes

    private static final double[][] CUBE = {{-1,-1,-1},{1,-1,-1},{1,-1,1},{-1,-1,1},{-1,1,-1},{1,1,-1},{1,1,1},{-1,1,1}};
    private static final int[][] CUBE_E = {{0,1},{1,2},{2,3},{3,0},{4,5},{5,6},{6,7},{7,4},{0,4},{1,5},{2,6},{3,7}};
    private static final double[][] OCT = {{1.4,0,0},{-1.4,0,0},{0,1.6,0},{0,-1.6,0},{0,0,1.4},{0,0,-1.4}};
    private static final int[][] OCT_E = {{0,2},{2,1},{1,3},{3,0},{4,2},{2,5},{5,3},{3,4},{0,4},{4,1},{1,5},{5,0}};

    private void drift() {
        String shape = drift.pick("shape");
        boolean motes = shape.equals("Motes");
        int count = (int) drift.num("amount") * (motes ? 8 : 1);
        double radius = drift.num("radius");
        int color = rgb(drift, "color");
        for (int i = 0; i < count; i++) {
            // Each shape has a home in the world and wraps to the far side when left behind.
            double ox = wrap(hash(i, 1) * radius * 2 + Math.sin(time * 0.11 + i) * 0.6 - view.x, radius * 2);
            double oz = wrap(hash(i, 2) * radius * 2 + Math.cos(time * 0.09 + i * 1.7) * 0.6 - view.z, radius * 2);
            double oy = ground - view.y + 0.8 + hash(i, 3) * 3.4 + Math.sin(time * 0.6 + i * 2.3) * 0.25;
            double edge = (radius - Math.max(Math.abs(ox), Math.abs(oz))) / (radius * 0.25);
            double near = Math.sqrt(ox * ox + oy * oy + oz * oz) - 1.2;
            double fade = Math.max(0, Math.min(1, Math.min(edge, near)));
            if (fade <= 0) continue;
            if (motes) {
                double pulse = 0.6 + 0.4 * Math.sin(time * 1.6 + i * 3.1);
                q.glow(ox, oy, oz, 0.14, argb(color, fade * pulse * 0.4));
                q.glow(ox, oy, oz, 0.035, argb(color, fade * pulse));
                continue;
            }
            boolean cube = shape.equals("Cubes") || (shape.equals("Mixed") && i % 2 == 0);
            double[][] points = cube ? CUBE : OCT;
            double spin = time * (0.5 + hash(i, 4) * 0.4) + i, cos = Math.cos(spin), sin = Math.sin(spin), scale = 0.2;
            for (int[] edgePair : cube ? CUBE_E : OCT_E) {
                double[] a = points[edgePair[0]], b = points[edgePair[1]];
                double ax = ox + (a[0] * cos - a[2] * sin) * scale, ay = oy + a[1] * scale, az = oz + (a[0] * sin + a[2] * cos) * scale;
                double bx = ox + (b[0] * cos - b[2] * sin) * scale, by = oy + b[1] * scale, bz = oz + (b[0] * sin + b[2] * cos) * scale;
                q.beam(ax, ay, az, bx, by, bz, 0.035, 0.035, argb(color, fade * 0.16), argb(color, fade * 0.16));
                q.beam(ax, ay, az, bx, by, bz, 0.01, 0.01, argb(color, fade * 0.85), argb(color, fade * 0.85));
            }
        }
    }

    private static double wrap(double v, double span) { return v - Math.floor(v / span + 0.5) * span; }

    private static double hash(int i, int salt) {
        double v = Math.sin(i * 127.1 + salt * 311.7) * 43758.5453;
        return v - Math.floor(v);
    }
}
