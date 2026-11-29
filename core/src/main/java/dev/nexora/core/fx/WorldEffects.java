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

    /** Minecraft's own particles that come with sword hits. */
    public enum Vanilla { CRIT, ENCHANTED_HIT, SWEEP, DAMAGE_HEART }

    /** A short one-off effect: a hit, an elimination or a sword swing. */
    static final class Burst {
        static final int HIT = 0, KILL = 1, SWING = 2, CRIT = 3, ENCHANT = 4, SWEEP = 5;
        final int kind, life;
        final double x, y, z;
        final float yaw;
        final int seed;
        int age;
        Burst(int kind, double x, double y, double z, float yaw, int life, int seed) {
            this.kind = kind; this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.life = life; this.seed = seed;
        }
    }

    static final int TRAIL_LIFE = 14, MAX_BURSTS = 24;

    private final Nexora nx;
    private final List<Circle> circles = new ArrayList<>();
    private final List<Point> trail = new ArrayList<>();
    private final List<Burst> bursts = new ArrayList<>();
    private int seed;
    private boolean wasGround = true, wasSwinging;
    private double lastX, lastY, lastZ;
    private boolean primed;

    public WorldEffects(Nexora nx) { this.nx = nx; }

    public void clear() { circles.clear(); trail.clear(); bursts.clear(); primed = false; }

    List<Circle> circles() { return circles; }
    List<Point> trail() { return trail; }
    List<Burst> bursts() { return bursts; }

    /** True while something short-lived still needs drawing. */
    boolean busy() { return !circles.isEmpty() || !trail.isEmpty() || !bursts.isEmpty(); }

    private Module on(String id) {
        Module m = nx.modules.get(id);
        return m.enabled && !nx.effectsPaused() ? m : null;
    }

    public void tick(Self s) {
        if (!primed) { wasGround = s.onGround; wasSwinging = s.swinging; lastX = s.x; lastY = s.y; lastZ = s.z; primed = true; }
        age();
        if (!s.hidden) {
            jumpCircles(s);
            trail(s);
            blade(s);
        }
        wasGround = s.onGround; wasSwinging = s.swinging;
        lastX = s.x; lastY = s.y; lastZ = s.z;
    }

    private void age() {
        for (Iterator<Circle> it = circles.iterator(); it.hasNext(); ) {
            Circle k = it.next();
            if (++k.age >= k.life) it.remove();
        }
        for (Iterator<Point> it = trail.iterator(); it.hasNext(); ) if (++it.next().age > TRAIL_LIFE) it.remove();
        for (Iterator<Burst> it = bursts.iterator(); it.hasNext(); ) {
            Burst b = it.next();
            if (++b.age >= b.life) it.remove();
        }
        if (nx.effectsPaused()) { circles.clear(); trail.clear(); bursts.clear(); }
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
        if (on("hit_effects") != null) add(new Burst(Burst.HIT, x, y, z, 0, 10, ++seed));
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
        Module m = on("kill_effect");
        if (m != null) add(new Burst(Burst.KILL, x, y, z, 0, m.pick("style").equals("Coin Shower") ? 34 : 24, ++seed));
    }
}
