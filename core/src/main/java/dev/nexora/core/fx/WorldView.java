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
    public long timeOfDay, ticks;
    public float partial;
    public int renderChunks = 8;
    /** Brightness around the player, 0..1. */
    public float ambient = 1;

    /** Y just above the highest block that stops rain in this column. */
    public abstract int rainHeight(int blockX, int blockZ);
}
