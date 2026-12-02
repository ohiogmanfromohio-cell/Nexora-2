package dev.nexora.core.fx;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Tracks when effects start and end, once per game tick. BodyEffects, Coins and WorldScene draw
 * them every frame, so motion stays smooth at any frame rate. No Minecraft particles are used.
 */
public final class WorldEffects {
    /** Snapshot of the local player, filled in by the platform layer. */
    public static final class Self {
        public double x, y, z, vy;
        public float yaw;
        public boolean onGround, swinging, holdingSword, flying;
        /** Spectating or invisible: nothing new is started around the body. */
        public boolean hidden;
    }

    static final class Circle {
        final double x, y, z; final int life; int age;
        Circle(double x, double y, double z, int life) { this.x = x; this.y = y; this.z = z; this.life = life; }
    }

    static final class Point {
        final double x, y, z; int age;
        Point(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }
    }

    /** One footprint on the ground: where, which way it points, and which foot. */
    static final class Print {
        final double x, y, z, forwardX, forwardZ; final int side; int age;
        Print(double x, double y, double z, double fx, double fz, int side) {
            this.x = x; this.y = y; this.z = z; forwardX = fx; forwardZ = fz; this.side = side;
        }
    }

    /** Minecraft's own particles that come with sword hits. */
    public enum Vanilla { CRIT, ENCHANTED_HIT, SWEEP, DAMAGE_HEART }

    /** A short one-off effect: a hit, an elimination or a sword swing. */
    static final class Burst {
        static final int HIT = 0, KILL = 1, SWING = 2, CRIT = 3, ENCHANT = 4, SWEEP = 5,
                COIN_HIT = 6, COIN_JUMP = 7, COIN_SHOWER = 8;
        final int kind, life;
        final double x, y, z;
        final float yaw;
        final int seed;
        int age;
        Burst(int kind, double x, double y, double z, float yaw, int life, int seed) {
            this.kind = kind; this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.life = life; this.seed = seed;
        }
    }

    static final int TRAIL_LIFE = 14, MAX_BURSTS = 24, COIN_LIFE = 40, MAX_DROPS = 40;

    private final Nexora nx;
    private final List<Circle> circles = new ArrayList<>();
    private final List<Point> trail = new ArrayList<>();
    private final List<Burst> bursts = new ArrayList<>();
    /** Coins left behind by Coin Trail. */
    private final List<Point> drops = new ArrayList<>();
    private final List<Print> prints = new ArrayList<>();
    /** Puffs kicked up by Sprint Dust; the seed makes each one different. */
    private final List<Point> dust = new ArrayList<>();
    private double stride;
    private int foot, dustTimer;
    private double walked;
    private int seed;
    private boolean wasGround = true, wasSwinging;
    private double lastX, lastY, lastZ;
    private boolean primed;

    public WorldEffects(Nexora nx) { this.nx = nx; }

    public void clear() { circles.clear(); trail.clear(); bursts.clear(); drops.clear(); prints.clear(); dust.clear(); primed = false; }

    List<Circle> circles() { return circles; }
    List<Point> trail() { return trail; }
    List<Burst> bursts() { return bursts; }
    List<Point> drops() { return drops; }
    public List<Print> prints() { return prints; }
    public List<Point> dust() { return dust; }

    /** How many ticks a piece of the motion trail lasts. */
    int trailLife() { return (int) Math.round(TRAIL_LIFE * nx.modules.get("motion_trail").num("length")); }

    /** Some styles need longer on screen than others. */
    private static int hitLife(String style) { return style.equals("Stars") || style.equals("Hearts") ? 16 : 10; }

    private static int killLife(String style) {
        switch (style) {
            case "Fireworks": return 44;
            case "Soul": return 36;
            case "Vortex": return 30;
            case "Lightning Strike": return 20;
            default: return 24;
        }
    }

    /** True while something short-lived still needs drawing. */
    boolean busy() { return !circles.isEmpty() || !trail.isEmpty() || !bursts.isEmpty() || !drops.isEmpty() || !prints.isEmpty() || !dust.isEmpty(); }

    private Module on(String id) {
        Module m = nx.modules.get(id);
        return m.enabled && !nx.effectsPaused() ? m : null;
    }

    public void tick(Self s) {
        if (!primed) { wasGround = s.onGround; wasSwinging = s.swinging; lastX = s.x; lastY = s.y; lastZ = s.z; primed = true; }
        age();
        nx.larp.advance(System.currentTimeMillis());
        if (!s.hidden) {
            coinJumps(s);
            coinTrail(s);
            jumpCircles(s);
            trail(s);
            blade(s);
            footprints(s);
            sprintDust(s);
        }
        wasGround = s.onGround; wasSwinging = s.swinging;
        lastX = s.x; lastY = s.y; lastZ = s.z;
    }

    private void age() {
        for (Iterator<Circle> it = circles.iterator(); it.hasNext(); ) {
            Circle k = it.next();
            if (++k.age >= k.life) it.remove();
        }
        int longest = trailLife();
        for (Iterator<Point> it = trail.iterator(); it.hasNext(); ) if (++it.next().age > longest) it.remove();
        for (Iterator<Burst> it = bursts.iterator(); it.hasNext(); ) {
            Burst b = it.next();
            if (++b.age >= b.life) it.remove();
        }
        for (Iterator<Point> it = drops.iterator(); it.hasNext(); ) if (++it.next().age >= COIN_LIFE) it.remove();
        int printLife = (int) Math.round(nx.modules.get("footprints").num("duration") * 20);
        for (Iterator<Print> it = prints.iterator(); it.hasNext(); ) if (++it.next().age >= printLife) it.remove();
        for (Iterator<Point> it = dust.iterator(); it.hasNext(); ) if (++it.next().age >= DUST_LIFE) it.remove();
        if (nx.effectsPaused()) { circles.clear(); trail.clear(); bursts.clear(); drops.clear(); prints.clear(); dust.clear(); }
    }

    private void jumpCircles(Self s) {
        Module m = on("jump_circles");
        if (m == null) { circles.clear(); return; }
        int life = Math.max(4, (int) Math.round(12 / m.num("speed")));
        boolean jumped = wasGround && !s.onGround && s.vy > 0.1 && !s.flying;
        boolean landed = !wasGround && s.onGround && !s.flying;
        if (jumped && m.on("jump")) circles.add(new Circle(s.x, lastY + 0.04, s.z, life));
        if (landed && m.on("land")) circles.add(new Circle(s.x, s.y + 0.04, s.z, life));
    }

    private void coinJumps(Self s) {
        Module m = on("coin_jump");
        if (m == null || s.flying) return;
        boolean jumped = wasGround && !s.onGround && s.vy > 0.1 && m.on("jump");
        boolean landed = !wasGround && s.onGround && m.on("land");
        if (jumped || landed) add(new Burst(Burst.COIN_JUMP, s.x, jumped ? lastY : s.y, s.z, 0, 14, ++seed));
    }

    private void coinTrail(Self s) {
        Module m = on("coin_trail");
        if (m == null) { drops.clear(); return; }
        double dx = s.x - lastX, dz = s.z - lastZ, step = Math.sqrt(dx * dx + dz * dz);
        if (step > 5) { drops.clear(); walked = 0; return; }
        walked += step;
        if (walked < m.num("spacing")) return;
        walked = 0;
        if (drops.size() >= MAX_DROPS) drops.remove(0);
        // Dropped just behind the player, from where they were a moment ago.
        drops.add(new Point(lastX, lastY, lastZ));
    }

    private void trail(Self s) {
        if (on("motion_trail") == null) { trail.clear(); return; }
        double dx = s.x - lastX, dy = s.y - lastY, dz = s.z - lastZ, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        // A large step is a teleport, so the old trail is dropped.
        if (d > 5) trail.clear();
        else if (d >= 0.05) {
            if (trail.isEmpty()) trail.add(new Point(lastX, lastY, lastZ));
            trail.add(new Point(s.x, s.y, s.z));
        }
    }

    static final int DUST_LIFE = 16, MAX_PRINTS = 80;
    public static final int MAX_DUST = 40;

    private void footprints(Self s) {
        Module m = on("footprints");
        if (m == null) { prints.clear(); return; }
        double dx = s.x - lastX, dz = s.z - lastZ, step = Math.sqrt(dx * dx + dz * dz);
        if (step > 5) { prints.clear(); stride = 0; return; }
        // Only while walking or running on the ground.
        if (!s.onGround || s.flying || step < 0.02) return;
        stride += step;
        if (stride < m.num("spacing")) return;
        stride = 0;
        double fx = dx / step, fz = dz / step, side = (foot++ & 1) == 0 ? 1 : -1;
        if (prints.size() >= MAX_PRINTS) prints.remove(0);
        prints.add(new Print(s.x - fz * 0.13 * side, s.y, s.z + fx * 0.13 * side, fx, fz, side > 0 ? 0 : 1));
    }

    private void sprintDust(Self s) {
        Module m = on("sprint_dust");
        if (m == null) { dust.clear(); return; }
        double dx = s.x - lastX, dz = s.z - lastZ;
        if (!nx.platform.sprinting() || !s.onGround || s.flying || dx * dx + dz * dz < 0.0025) return;
        dustTimer += (int) Math.round(m.num("amount") * 2);
        if (dustTimer < 4) return;
        dustTimer = 0;
        if (dust.size() >= MAX_DUST) dust.remove(0);
        dust.add(new Point(lastX, s.y, lastZ));
    }

    private void blade(Self s) {
        Module m = on("blade");
        if (m == null || !s.holdingSword || !s.swinging || wasSwinging) return;
        add(new Burst(Burst.SWING, 0, 0, 0, s.yaw, 7, ++seed));
    }

    private void add(Burst b) {
        if (bursts.size() >= MAX_BURSTS) bursts.remove(0);
        bursts.add(b);
    }

    public void hit(double x, double y, double z) {
        Module sparks = on("hit_effects");
        if (sparks != null) add(new Burst(Burst.HIT, x, y, z, 0, hitLife(sparks.pick("style")), ++seed));
        if (on("coin_hits") != null) add(new Burst(Burst.COIN_HIT, x, y, z, 0, 14, ++seed));
    }

    /**
     * Called when the game is about to create one of its sword particles. True means NEXORA draws
     * its own version, so the platform must not create the original.
     */
    public boolean replaces(Vanilla particle, double x, double y, double z) {
        Module m = on("sword_fx");
        if (m == null) return false;
        if (particle == Vanilla.DAMAGE_HEART) return m.on("hearts");
        if (!m.on(particle == Vanilla.CRIT ? "crit" : particle == Vanilla.ENCHANTED_HIT ? "enchant" : "sweep")) return false;
        int kind = particle == Vanilla.CRIT ? Burst.CRIT : particle == Vanilla.ENCHANTED_HIT ? Burst.ENCHANT : Burst.SWEEP;
        // The game asks for dozens of particles per hit; together they become one effect.
        for (Burst b : bursts) {
            double dx = b.x - x, dy = b.y - y, dz = b.z - z;
            if (b.kind == kind && b.age < 6 && dx * dx + dy * dy + dz * dz < 6.25) return true;
        }
        add(new Burst(kind, x, y, z, 0, kind == Burst.SWEEP ? 7 : 9, ++seed));
        return true;
    }

    public void eliminated(double x, double y, double z) {
        Module finish = on("kill_effect");
        if (finish != null) add(new Burst(Burst.KILL, x, y, z, 0, killLife(finish.pick("style")), ++seed));
        if (on("coin_shower") != null) add(new Burst(Burst.COIN_SHOWER, x, y, z, 0, 34, ++seed));
        nx.larp.eliminated();
    }
}
