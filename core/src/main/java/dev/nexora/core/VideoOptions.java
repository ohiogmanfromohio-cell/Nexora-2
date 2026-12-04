package dev.nexora.core;

/** The few Minecraft video settings FPS Boost may lower. Values are plain integers. */
public interface VideoOptions {
    enum Option {
        RENDER_DISTANCE, PARTICLES, GRAPHICS, SMOOTH_LIGHTING, ENTITY_SHADOWS, CLOUDS,
        /** 1 on, 0 off. */
        VSYNC,
        /** The game's frame rate cap; its highest value means no cap. */
        FRAME_LIMIT,
        /** Entity draw distance in percent. */
        ENTITY_DISTANCE,
        BIOME_BLEND, TRANSPARENCY,
        /** How far from you the world is simulated; only ever capped. */
        SIMULATION_DISTANCE,
        /** How far rain and snow are drawn around you; only ever capped. */
        WEATHER_RADIUS
    }

    boolean supports(Option option);
    int read(Option option);
    void write(Option option, int value);
    /** The fastest (or "off") value of a setting other than render distance. */
    int lowest(Option option);
    /** Called once after a batch of writes, for anything that needs the world redrawn. */
    void applied(java.util.Set<Option> changed);
}
