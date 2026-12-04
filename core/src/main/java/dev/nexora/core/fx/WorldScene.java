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
    private final Precipitation weather;
    private final BodyEffects body;
    private final Coins coins;
    private final Auroras auroras;
    private final Atmosphere atmosphere;
    private final LarpSky larpSky;
    private final HitboxArt hitboxes;
    private final GroundArt groundArt;
    private final Wonders wonders;
    private final Skylights skylights;
    private final Critters critters;
    private final Module rays, circles, drift;
    private double ground = Double.NaN, lastTime;
    private double time;
    private WorldView view;

    public WorldScene(Nexora nx, WorldEffects effects) {
        this.nx = nx; this.effects = effects;
        weather = new Precipitation(nx, q);
        body = new BodyEffects(nx, effects, q);
        coins = new Coins(nx, effects, q);
        auroras = new Auroras(nx, q);
        atmosphere = new Atmosphere(nx, q);
        larpSky = new LarpSky(nx, q);
        hitboxes = new HitboxArt(nx, q);
        groundArt = new GroundArt(nx, effects, q);
        wonders = new Wonders(nx, q);
        skylights = new Skylights(nx, q);
        critters = new Critters(nx, q);
        rays = nx.modules.get("sun_rays");
        circles = nx.modules.get("jump_circles"); drift = nx.modules.get("drift");
    }

    /** True when render() would draw anything, so platforms can skip their setup. */
    public boolean active() {
        if (nx.effectsPaused()) return false;
        for (String id : ALWAYS) if (nx.modules.get(id).enabled) return true;
        return effects.busy();
    }
    private static final String[] ALWAYS = {"sky", "sun_rays", "mist", "drift", "weather", "glow", "coins",
            "coin_crown", "coin_rain", "candles",
            "aurora_pillars", "aurora_corona", "starfield", "shooting_stars", "fireflies", "petals", "btc_moon", "laser_eyes",
            "wings", "hitboxes", "rainbow", "milky_way", "sky_planet", "dust_motes", "bubbles", "ground_ring", "block_outline",
            "dusk_glow", "sky_halos", "eclipse", "comet", "constellations", "lightning", "butterflies", "wind_lines", "breath"};

    /** True while Block Outline draws the highlight itself, so the platform should skip the game's. */
    public boolean replacesBlockOutline() { return !nx.effectsPaused() && groundArt.replacesOutline(); }

    /** How far out platforms should collect entities for Custom Hitboxes, or 0 when it is off. */
    public double hitboxRange() { return nx.effectsPaused() ? 0 : hitboxes.range(); }

    /** Quads emitted by the last render call. */
    public int quads() { return q.count; }

    public void render(WorldView v, WorldSink out) {
        q.count = 0;
        nx.wingsDrawn = false;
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
        atmosphere.sky(v, time);
        auroras.render(v, time);
        if (wonders.any()) wonders.render(v, time);
        if (skylights.any()) skylights.render(v, time);
        larpSky.moon(v, time);
        if (rays.enabled) rays();
        if (atmosphere.mist.enabled) atmosphere.mist(v, time, ground);
        if (circles.enabled) circles();
        if (drift.enabled) drift();
        atmosphere.close(v, time, ground);
        if (critters.any()) critters.render(v, time, ground);
        body.render(v, time);
        groundArt.render(v, time, ground);
        hitboxes.render(v, time);
        larpSky.lasers(v, time);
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
    private double skyRadius() { return skyRadius(view); }
    /** How thick the mist is above a point in the world, from 0 to 1. */
    public static double mistDensity(double x, double z, double drift, int layer) {
        return Atmosphere.density(x, z, drift, layer);
    }

    static double skyRadius(WorldView v) { return Math.max(48, v.renderChunks * 16 * 1.3); }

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
        int beams = (int) rays.num("count");
        double stretch = rays.num("reach"), spun = time * rays.num("spin");
        for (int i = 0; i < beams; i++) {
            double a = i * TAU / beams + spun * 0.015 + 0.18 * Math.sin(i * 2.7);
            // Capped so long beams stay inside the view range.
            double length = d * Math.min(0.61, (0.38 + 0.17 * Math.sin(spun * 0.33 + i * 2.1)) * stretch);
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

    // ---------------------------------------------------------------- jump circles

    private void circles() {
        double size = circles.num("size");
        int color = rgb(circles, "color"), second = circles.on("two_tone") ? rgb(circles, "color2") : color;
        String style = circles.pick("style");
        for (WorldEffects.Circle k : effects.circles()) {
            double t = Math.min(1, (k.age + view.partial) / k.life);
            double r = 0.25 + size * (1 - (1 - t) * (1 - t)), fade = 0.95 * (1 - t * t);
            double x = k.x - view.x, y = k.y - view.y, z = k.z - view.z;
            if (style.equals("Double")) {
                q.ring(x, y, z, r, 0.1, 0, TAU, color, fade);
                q.ring(x, y, z, r * 0.6, 0.07, 0, TAU, second, fade * 0.7);
            } else if (style.equals("Ripple")) {
                for (int i = 0; i < 3; i++)
                    if (r - i * 0.3 > 0.1)
                        q.ring(x, y, z, r - i * 0.3, 0.07, 0, TAU, i % 2 == 0 ? color : second, fade * (1 - i * 0.28));
            } else if (style.equals("Arcs")) {
                for (int i = 0; i < 3; i++)
                    q.ring(x, y, z, r, 0.13, t * 3 + i * TAU / 3, Math.PI / 2.4, i % 2 == 0 ? color : second, fade);
            } else if (style.equals("Hexagon")) {
                polygon(x, y, z, r, 6, 1, t * 1.6, color, fade);
                polygon(x, y, z, r * 0.68, 6, 1, -t * 2.4, second, fade * 0.8);
            } else if (style.equals("Star")) {
                polygon(x, y, z, r, 5, 2, t * 1.8, color, fade);
                q.ring(x, y, z, r * 1.04, 0.06, 0, TAU, second, fade * 0.8);
            } else if (style.equals("Rune")) {
                // Two triangles inside two circles, with marks turning between them.
                q.ring(x, y, z, r, 0.05, 0, TAU, color, fade);
                q.ring(x, y, z, r * 0.74, 0.04, 0, TAU, color, fade * 0.85);
                polygon(x, y, z, r * 0.74, 3, 1, t * 1.4, second, fade);
                polygon(x, y, z, r * 0.74, 3, 1, t * 1.4 + Math.PI / 3, second, fade);
                for (int i = 0; i < 12; i++) {
                    double a = i * TAU / 12 - t * 1.8, wide = i % 3 == 0 ? 0.034 : 0.018;
                    q.beam(x + Math.cos(a) * r * 0.8, y, z + Math.sin(a) * r * 0.8,
                            x + Math.cos(a) * r * 0.93, y, z + Math.sin(a) * r * 0.93, wide, wide,
                            argb(color, fade), argb(color, fade));
                }
            } else if (style.equals("Shockwave")) {
                // A low wall of light that races outwards.
                double tall = 0.55 * (1 - t);
                for (int i = 0; i < 48; i++) {
                    double a = i * TAU / 48, b = (i + 1) * TAU / 48;
                    double ax = x + Math.cos(a) * r, az = z + Math.sin(a) * r, bx = x + Math.cos(b) * r,
                            bz = z + Math.sin(b) * r;
                    q.corner(ax, y, az, argb(color, fade * 0.8)); q.corner(bx, y, bz, argb(color, fade * 0.8));
                    q.corner(bx, y + tall, bz, argb(second, 0)); q.corner(ax, y + tall, az, argb(second, 0));
                }
                q.ring(x, y, z, r, 0.2, 0, TAU, color, fade);
            } else q.ring(x, y, z, r, 0.14, 0, TAU, color, fade);
        }
    }

    /** A glowing outline on the ground; skip 2 over five corners draws a star. */
    private void polygon(double x, double y, double z, double r, int corners, int skip, double turn, int color, double fade) {
        for (int i = 0; i < corners; i++) {
            double a = turn + i * TAU / corners, b = turn + (i + skip) * TAU / corners;
            double ax = x + Math.cos(a) * r, az = z + Math.sin(a) * r, bx = x + Math.cos(b) * r, bz = z + Math.sin(b) * r;
            q.beam(ax, y, az, bx, y, bz, 0.07, 0.07, argb(color, fade * 0.22), argb(color, fade * 0.22));
            q.beam(ax, y, az, bx, y, bz, 0.022, 0.022, argb(mix(color, 0xFFFFFF, 0.3), fade),
                    argb(mix(color, 0xFFFFFF, 0.3), fade));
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
        double clock = time * drift.num("speed");
        boolean flat = shape.equals("Stars") || shape.equals("Hearts"), crystals = shape.equals("Crystals");
        for (int i = 0; i < count; i++) {
            // Each shape has a home in the world and wraps to the far side when left behind.
            double ox = wrap(hash(i, 1) * radius * 2 + Math.sin(clock * 0.11 + i) * 0.6 - view.x, radius * 2);
            double oz = wrap(hash(i, 2) * radius * 2 + Math.cos(clock * 0.09 + i * 1.7) * 0.6 - view.z, radius * 2);
            double oy = ground - view.y + 0.8 + hash(i, 3) * 3.4 + Math.sin(clock * 0.6 + i * 2.3) * 0.25;
            double edge = (radius - Math.max(Math.abs(ox), Math.abs(oz))) / (radius * 0.25);
            double near = Math.sqrt(ox * ox + oy * oy + oz * oz) - 1.2;
            double fade = Math.max(0, Math.min(1, Math.min(edge, near)));
            if (fade <= 0) continue;
            if (motes) {
                double pulse = 0.6 + 0.4 * Math.sin(clock * 1.6 + i * 3.1);
                q.glow(ox, oy, oz, 0.14, argb(color, fade * pulse * 0.4));
                q.glow(ox, oy, oz, 0.035, argb(color, fade * pulse));
                continue;
            }
            if (flat) {
                // Charms swing gently from side to side rather than spinning flat.
                boolean heart = shape.equals("Hearts");
                double swing = heart ? 0.3 * Math.sin(clock * 1.3 + i) : clock * 0.7 + i;
                q.charm(ox, oy, oz, heart ? Quads.HEART : Quads.STAR, 0.17 + 0.09 * hash(i, 5), swing, color, fade * 0.9);
                continue;
            }
            if (crystals) {
                crystal(ox, oy, oz, 0.12 + 0.1 * hash(i, 5), clock * (0.6 + hash(i, 4) * 0.5) + i, color, fade);
                continue;
            }
            boolean cube = shape.equals("Cubes") || (shape.equals("Mixed") && i % 2 == 0);
            double[][] points = cube ? CUBE : OCT;
            double spin = clock * (0.5 + hash(i, 4) * 0.4) + i, cos = Math.cos(spin), sin = Math.sin(spin), scale = 0.2;
            for (int[] edgePair : cube ? CUBE_E : OCT_E) {
                double[] a = points[edgePair[0]], b = points[edgePair[1]];
                double ax = ox + (a[0] * cos - a[2] * sin) * scale, ay = oy + a[1] * scale, az = oz + (a[0] * sin + a[2] * cos) * scale;
                double bx = ox + (b[0] * cos - b[2] * sin) * scale, by = oy + b[1] * scale, bz = oz + (b[0] * sin + b[2] * cos) * scale;
                q.beam(ax, ay, az, bx, by, bz, 0.035, 0.035, argb(color, fade * 0.16), argb(color, fade * 0.16));
                q.beam(ax, ay, az, bx, by, bz, 0.01, 0.01, argb(color, fade * 0.85), argb(color, fade * 0.85));
            }
        }
    }

    /** A six-sided gem with see-through faces that catch the light as it turns. */
    private void crystal(double x, double y, double z, double size, double spin, int color, double fade) {
        q.glow(x, y, z, size * 2.6, argb(color, fade * 0.25));
        for (int i = 0; i < 6; i++) {
            double a = spin + i * TAU / 6, b = spin + (i + 1) * TAU / 6;
            double ax = x + Math.cos(a) * size, az = z + Math.sin(a) * size;
            double bx = x + Math.cos(b) * size, bz = z + Math.sin(b) * size;
            double shine = 0.5 + 0.5 * Math.sin(a * 2 + 0.7);
            int face = argb(mix(color, 0xFFFFFF, shine * 0.55), fade * (0.35 + 0.3 * shine));
            for (int end = -1; end <= 1; end += 2) {
                double tip = y + end * size * 2.1;
                q.corner(ax, y, az, face); q.corner(bx, y, bz, face);
                q.corner(x, tip, z, argb(color, fade * 0.8)); q.corner(x, tip, z, argb(color, fade * 0.8));
                q.beam(ax, y, az, x, tip, z, 0.006, 0.006, argb(mix(color, 0xFFFFFF, 0.6), fade),
                        argb(mix(color, 0xFFFFFF, 0.6), fade));
            }
        }
    }

    private static double wrap(double v, double span) { return v - Math.floor(v / span + 0.5) * span; }

    private static double hash(int i, int salt) {
        double v = Math.sin(i * 127.1 + salt * 311.7) * 43758.5453;
        return v - Math.floor(v);
    }
}
