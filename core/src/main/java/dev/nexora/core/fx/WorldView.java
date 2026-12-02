package dev.nexora.core.fx;

/** What the world renderer needs to know each frame. Filled in by the platform layer. */
public abstract class WorldView {
    /** Eye position, interpolated for this frame. */
    public double x, y, z;
    public double feetY;
    /** Camera position relative to the eyes: zero in first person, behind or ahead in third person. */
    public double cameraX, cameraY, cameraZ;
    /** False while spectating or invisible. */
    public boolean bodyVisible = true;
    public boolean onGround;
    /** Where your head is turned, in degrees, as Minecraft measures it. */
    public float yaw, pitch;
    /** Which way your body faces; it lags behind the head. */
    public float bodyYaw;
    /** How far into the elytra pose the player is: 0 upright, 1 fully gliding. */
    public float glide;
    /** Entities that Custom Hitboxes may outline, refilled each frame while it is on. */
    public final java.util.List<Target> targets = new java.util.ArrayList<>();
    /** Faces of the block you are looking at, in world coordinates, as {minX, minY, minZ, maxX, maxY, maxZ}. */
    public final java.util.List<double[]> blockBoxes = new java.util.ArrayList<>();
    /** False when the server asks clients to hide debug details, which also hides vanilla hitboxes. */
    public boolean hitboxesAllowed = true;
    public long timeOfDay, ticks;
    public float partial;
    public int renderChunks = 8;
    /** Brightness around the player, 0..1. */
    public float ambient = 1;

    /**
     * Adds one entity's true hitbox, given in world coordinates. Anything the player cannot see
     * (invisible or spectating) is dropped here, so it can never be outlined.
     */
    public Target target(int kind, boolean self, boolean unseen, double minX, double minY, double minZ,
                         double maxX, double maxY, double maxZ) {
        Target t = new Target();
        t.kind = kind; t.self = self;
        t.minX = minX - x; t.minY = minY - y; t.minZ = minZ - z;
        t.maxX = maxX - x; t.maxY = maxY - y; t.maxZ = maxZ - z;
        if (!unseen) targets.add(t);
        return t;
    }

    /** One entity's box, relative to the player's eyes. */
    public static final class Target {
        public static final int PLAYER = 0, HOSTILE = 1, PASSIVE = 2, ITEM = 3, PROJECTILE = 4, OTHER = 5;
        public int kind;
        public boolean self;
        public double minX, minY, minZ, maxX, maxY, maxZ;
        /** Eye height above the bottom of the box, or 0 for things without eyes. */
        public double eye;
        public double lookX, lookY, lookZ;
    }

    /** Y just above the highest block that stops rain in this column. */
    public abstract int rainHeight(int blockX, int blockZ);
}
