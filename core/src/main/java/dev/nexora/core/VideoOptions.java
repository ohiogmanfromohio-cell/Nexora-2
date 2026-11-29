package dev.nexora.core;

/** The few Minecraft video settings FPS Boost may lower. Values are plain integers. */
public interface VideoOptions {
    enum Option { RENDER_DISTANCE, PARTICLES, GRAPHICS, SMOOTH_LIGHTING, ENTITY_SHADOWS, CLOUDS }

    boolean supports(Option option);
    int read(Option option);
    void write(Option option, int value);
    /** The cheapest (or "off") value of a setting other than render distance. */
    int lowest(Option option);
    /** Called once after a batch of writes, for anything that needs the world redrawn. */
    void applied(java.util.Set<Option> changed);
}
