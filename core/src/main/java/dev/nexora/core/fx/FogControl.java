package dev.nexora.core.fx;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;

/**
 * Custom Fog. It only changes the numbers of the game's own fog, which the graphics card applies
 * anyway, so nothing extra is drawn. It can bring fog closer but never push it farther away, so
 * water, lava, Nether and blindness fog can never be cleared with it.
 */
public final class FogControl {
    private final Nexora nx;
    private final Module fog;

    public FogControl(Nexora nx) {
        this.nx = nx;
        fog = nx.modules.get("fog");
    }

    /** Platforms call this each time the game sets up fog, which shows the hook is connected. */
    public boolean active() {
        nx.fogHooked = true;
        return fog.enabled && !nx.effectsPaused();
    }

    private float wantedEnd() { return (float) fog.num("distance"); }

    /** Where fog is complete, in blocks. Never beyond where the game's own fog was complete. */
    public float end(float gameEnd) { return Math.min(gameEnd, wantedEnd()); }

    /** Where fog begins. Softer fog begins closer to you and builds up more gradually. */
    public float start(float gameStart, float gameEnd) {
        float end = end(gameEnd);
        return Math.min(Math.min(gameStart, end - 1), end * (1 - (float) fog.num("softness")));
    }

    /** Blends the game's fog colour towards the chosen one. Channels are 0..1. */
    public float[] color(float red, float green, float blue, float ambient) {
        int tint = fog.color("color", nx.prefs.accentColor());
        float mix = (float) fog.num("strength");
        // At night the fog darkens with the world instead of glowing.
        float light = fog.on("dim") ? 0.18f + 0.82f * Math.max(0, Math.min(1, ambient)) : 1;
        return new float[]{
            red + (((tint >> 16) & 255) / 255f * light - red) * mix,
            green + (((tint >> 8) & 255) / 255f * light - green) * mix,
            blue + ((tint & 255) / 255f * light - blue) * mix,
        };
    }
}
