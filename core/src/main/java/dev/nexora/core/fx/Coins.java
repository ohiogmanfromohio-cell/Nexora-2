package dev.nexora.core.fx;

import static dev.nexora.core.fx.Quads.argb;
import static dev.nexora.core.fx.Quads.clamp;
import static dev.nexora.core.fx.Quads.mix;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;
import dev.nexora.core.fx.WorldEffects.Burst;
import dev.nexora.core.fx.WorldEffects.Point;
import dev.nexora.core.larp.Larp;
import java.util.List;

/**
 * Bitcoin Larp's world cosmetics: spinning 3D coins stamped with the Bitcoin or Litecoin currency
 * sign, used in several ways, and a ring of candles showing the made-up price.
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
    private final Module orbit, crown, rain, trail, jumps, hits, shower, candles;
    private WorldView view;
    private double time;
    /** How many sides each coin gets; small and numerous coins use fewer. */
    private int sides = SIDES;

    Coins(Nexora nx, WorldEffects effects, Quads q) {
        this.nx = nx; this.effects = effects; this.q = q;
        orbit = nx.modules.get("coins"); crown = nx.modules.get("coin_crown"); rain = nx.modules.get("coin_rain");
        trail = nx.modules.get("coin_trail"); jumps = nx.modules.get("coin_jump"); hits = nx.modules.get("coin_hits");
        shower = nx.modules.get("coin_shower"); candles = nx.modules.get("candles");
    }

    private Module owner(Burst b) {
        return b.kind == Burst.COIN_HIT ? hits : b.kind == Burst.COIN_JUMP ? jumps
                : b.kind == Burst.COIN_SHOWER ? shower : null;
    }

    boolean hasWork() {
        if (orbit.enabled || crown.enabled || rain.enabled) return true;
        if (trail.enabled && !effects.drops().isEmpty()) return true;
        for (Burst b : effects.bursts()) {
            Module m = owner(b);
            if (m != null && m.enabled) return true;
        }
        return false;
    }

    /** The coins themselves; drawn on the solid layer. */
    void solid(WorldView v, double seconds) { view = v; time = seconds; each(false); }

    /** The soft light around each coin; drawn on the translucent layer. */
    void light(WorldView v, double seconds) { view = v; time = seconds; each(true); }

    private void each(boolean light) {
        if (orbit.enabled && view.bodyVisible) orbiting(light);
        if (crown.enabled && view.bodyVisible) crown(light);
        if (rain.enabled) rain(light);
        if (trail.enabled) drops(light);
        for (Burst b : effects.bursts()) {
            Module m = owner(b);
            if (m == null || !m.enabled) continue;
            if (b.kind == Burst.COIN_SHOWER) shower(b, light);
            else if (b.kind == Burst.COIN_JUMP) hop(b, light);
            else struck(b, light);
        }
    }

    private static boolean isBitcoin(Module m, int i) {
        String type = m.pick("coin");
        return type.equals("Bitcoin") || (type.equals("Mixed") && i % 2 == 0);
    }

    private void orbiting(boolean light) {
        int count = (int) orbit.num("amount");
        double radius = orbit.num("radius"), size = orbit.num("size"), speed = orbit.num("speed");
        double base = view.feetY - view.y + orbit.num("height");
        for (int i = 0; i < count; i++) {
            double a = time * speed * 0.7 + i * TAU / count;
            double x = Math.cos(a) * radius, z = Math.sin(a) * radius;
            double y = base + 0.16 * Math.sin(time * 1.7 + i * 1.9);
            // Solid coins cannot fade, so they shrink away instead of blocking the view.
            double scale = q.near(x, y, z);
            put(x, y, z, size * scale, time * speed * 2.2 + i * 1.3, isBitcoin(orbit, i), light);
        }
    }

    private void crown(boolean light) {
        int count = (int) crown.num("amount");
        double size = crown.num("size"), speed = crown.num("speed");
        double base = view.feetY - view.y + 2.25;
        for (int i = 0; i < count; i++) {
            double a = time * speed * 1.1 + i * TAU / count;
            double x = Math.cos(a) * 0.45, z = Math.sin(a) * 0.45;
            double y = base + 0.04 * Math.sin(time * 2.3 + i * 2);
            put(x, y, z, size * q.near(x, y, z), -a + Math.PI / 2, isBitcoin(crown, i), light);
        }
    }

    private void rain(boolean light) {
        int count = (int) rain.num("amount");
        if (rain.on("pump") && nx.larp.pumping()) count *= 2;
        double radius = rain.num("radius"), size = rain.num("size"), speed = rain.num("speed");
        double feet = view.feetY - view.y, tall = 6;
        for (int i = 0; i < count; i++) {
            // Each coin has a fixed column in the world, so walking moves past them.
            double x = wrap(BodyEffects.hash(i, 61) * radius * 2 - view.x, radius * 2);
            double z = wrap(BodyEffects.hash(i, 62) * radius * 2 - view.z, radius * 2);
            double fall = (BodyEffects.hash(i, 63) + time * speed * (0.16 + 0.07 * BodyEffects.hash(i, 64))) % 1;
            double y = feet + tall * (1 - fall);
            // Coins grow in at the top and shrink into the ground.
            double grow = clamp(fall * 8) * clamp((1 - fall) * 12);
            put(x, y, z, size * grow * q.near(x, y, z), time * 3 + i * 1.7, isBitcoin(rain, i), light);
        }
    }

    private static double wrap(double v, double span) { return v - Math.floor(v / span + 0.5) * span; }

    private void drops(boolean light) {
        double size = trail.num("size");
        int i = 0;
        for (Point p : effects.drops()) {
            double age = p.age + view.partial;
            double t = clamp(age / WorldEffects.COIN_LIFE);
            double x = p.x - view.x, z = p.z - view.z;
            double y = p.y - view.y + 0.18 + 0.35 * Math.sin(Math.PI * clamp(age / 10));
            double grow = clamp(age / 3) * clamp((1 - t) * 3);
            // Counting from the coordinates keeps a coin's type the same as older ones disappear.
            int kind = (int) Math.abs(Math.floor(p.x * 7) + Math.floor(p.z * 13));
            put(x, y, z, size * grow * q.near(x, y, z), age * 0.35 + i++, isBitcoin(trail, kind), light);
        }
    }

    /** A flat ring of coins spreading from the feet. */
    private void hop(Burst b, boolean light) {
        double age = b.age + view.partial, t = clamp(age / b.life);
        int count = (int) jumps.num("amount");
        double out = 0.25 + 1.15 * (1 - (1 - t) * (1 - t));
        for (int i = 0; i < count; i++) {
            double a = i * TAU / count + b.seed;
            double x = b.x - view.x + Math.cos(a) * out, z = b.z - view.z + Math.sin(a) * out;
            double y = b.y - view.y + 0.15 + 0.6 * Math.sin(Math.PI * t);
            double grow = clamp((1 - t) * 3) * clamp(t * 8);
            put(x, y, z, jumps.num("size") * grow * q.near(x, y, z), age * 0.6 + i, isBitcoin(jumps, i), light);
        }
    }

    /** A few coins knocked loose from a target. */
    private void struck(Burst b, boolean light) {
        double age = (b.age + view.partial) / 20.0, t = clamp((b.age + view.partial) / b.life);
        int count = (int) hits.num("amount");
        for (int i = 0; i < count; i++) {
            double a = i * 2.399963 + b.seed, out = 1.1 + 1.6 * BodyEffects.hash(b.seed, i);
            double up = 1.5 + 2.5 * BodyEffects.hash(b.seed, i + 30);
            double x = b.x - view.x + Math.cos(a) * out * age;
            double z = b.z - view.z + Math.sin(a) * out * age;
            double y = b.y - view.y + up * age - 6 * age * age;
            double grow = clamp((1 - t) * 3) * clamp(t * 9);
            put(x, y, z, hits.num("size") * grow * q.near(x, y, z), age * 14 + i, isBitcoin(hits, i), light);
        }
    }

    private void shower(Burst b, boolean light) {
        double age = (b.age + view.partial) / 20.0, t = clamp((b.age + view.partial) / b.life);
        double size = shower.num("size");
        double shrink = clamp((1 - t) * 4) * clamp(t * 12);
        int count = (int) shower.num("amount");
        for (int i = 0; i < count; i++) {
            double a = i * 2.399963, out = (0.7 + 1.5 * BodyEffects.hash(b.seed, i)) * size;
            double up = 3.4 + 2.4 * BodyEffects.hash(b.seed, i + 30);
            double x = b.x - view.x + Math.cos(a) * out * age;
            double z = b.z - view.z + Math.sin(a) * out * age;
            double y = b.y - view.y + 0.9 + up * age - 4.6 * age * age;
            put(x, Math.max(b.y - view.y + 0.1, y), z, 0.15 * size * shrink * q.near(x, y, z), age * 11 + i,
                    isBitcoin(shower, i), light);
        }
        if (light) q.glow(b.x - view.x, b.y - view.y + 0.9, b.z - view.z, 0.9 * size,
                argb(0xFFD167, (1 - t) * (1 - t) * 0.7));
    }

    /** True while the Candle Ring should be drawn on the translucent layer. */
    boolean hasChart() { return candles.enabled && view.bodyVisible; }

    /** The made-up price chart wrapped into a ring around the player. */
    void chart(WorldView v, double seconds) {
        view = v; time = seconds;
        if (!hasChart()) return;
        List<Larp.Candle> list = nx.larp.candles();
        double low = Double.MAX_VALUE, high = 0;
        for (Larp.Candle c : list) { low = Math.min(low, c.low); high = Math.max(high, c.high); }
        double span = Math.max(1, high - low);
        double radius = candles.num("radius"), speed = candles.num("speed");
        double base = view.feetY - view.y + candles.num("height");
        for (int i = 0; i < list.size(); i++) {
            Larp.Candle c = list.get(i);
            // A gap after the newest candle shows where the chart starts and ends.
            double a = time * speed * 0.35 + i * TAU / (Larp.CANDLES + 3);
            double x = Math.cos(a) * radius, z = Math.sin(a) * radius;
            double open = base + (c.open - low) / span, close = base + (c.close - low) / span;
            double bottom = base + (c.low - low) / span, top = base + (c.high - low) / span;
            double fade = q.near(x, close, z) * (0.35 + 0.65 * (i + 1.0) / list.size());
            int color = c.close >= c.open ? 0x35D07F : 0xFF5566;
            double from = Math.min(open, close), to = Math.max(Math.max(open, close), from + 0.025);
            q.beam(x, bottom, z, x, top, z, 0.007, 0.007, argb(color, fade * 0.8), argb(color, fade * 0.8));
            q.beam(x, from, z, x, to, z, 0.035, 0.035, argb(color, fade * 0.95), argb(color, fade * 0.95));
        }
    }

    private void put(double x, double y, double z, double radius, double spin, boolean bitcoin, boolean light) {
        if (radius < 0.005) return;
        int[] tones = bitcoin ? GOLD : SILVER;
        if (light) q.glow(x, y, z, radius * 2.1, argb(tones[1], 0.16));
        else {
            sides = radius < 0.125 ? 12 : SIDES;
            coin(x, y, z, radius, spin, tones, bitcoin ? BITCOIN : LITECOIN);
        }
    }

    private void coin(double x, double y, double z, double radius, double spin, int[] tones, double[][] sign) {
        // Right and normal vectors of a coin standing upright and turning about the vertical axis.
        double rx = Math.cos(spin), rz = Math.sin(spin), nx0 = -rz, nz0 = rx;
        double half = radius * 0.11;
        double side = (q.camX - x) * nx0 + (q.camZ - z) * nz0 >= 0 ? 1 : -1;

        for (int i = 0; i < sides; i++) {
            double a = i * TAU / sides, b = (i + 1) * TAU / sides, m = (a + b) / 2;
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
        for (int i = 0; i < sides; i++) {
            double a = i * TAU / sides, b = (i + 1) * TAU / sides, m = (a + b) / 2;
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
