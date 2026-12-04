package dev.nexora.core;

/** Everything the core needs to know about the running game. Implemented by the Fabric layer. */
public interface Platform {
    enum Input { FORWARD, LEFT, BACK, RIGHT, JUMP, SPRINT, SNEAK, ATTACK_BUTTON, USE_BUTTON }

    String username();
    boolean inWorld();
    /** Human-readable session, e.g. a server address or "Singleplayer". */
    String session();
    int fps();
    /** Latency in ms, or -1 when unknown. */
    int ping();
    double x();
    double y();
    double z();
    float yaw();
    float pitch();
    float health();
    boolean sprinting();
    boolean sneaking();
    boolean pressed(Input input);
    /** Brightness around the player, 0 (dark) to 1 (daylight). */
    float ambient();
    /** Whether this version has the 1.9+ attack cooldown. */
    boolean hasAttackCooldown();
    /** Charge from 0 to 1 when the game would show it under the crosshair, otherwise -1. */
    float attackCooldown();
    /** True if the name is in the current server's player list. */
    boolean isOnline(String playerName);
    void clickSound(float volume);
    void copy(String text);
    /** Wear left on helmet, chest, legs and boots as 0..100, or -1 for nothing worn. Empty if unknown. */
    default int[] armorWear() { return new int[0]; }
    /** The world's time of day in ticks (0 is sunrise), or -1 if unknown. */
    default long worldTime() { return -1; }
    /** How hard it is raining, 0..1. */
    default float rain() { return 0; }
    /** Vertical field of view in degrees. */
    default float fov() { return 70; }
    /** False in the Nether and the End, which have no sun, moon or stars of the usual kind. */
    default boolean overworld() { return true; }
    /** Whether this game version can blur the world behind menus. */
    boolean supportsBlur();
}
