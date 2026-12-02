package dev.nexora.core.fx;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;

/**
 * Custom Fog. It only changes the numbers of the game's own fog, which the graphics card applies
 * anyway, so nothing extra is drawn. It can bring fog closer but never push it farther away, so
 * water, lava, Nether and blindness fog can never be cleared with it. Every extra (valley fog, rain,
 * breathing) only ever makes the fog closer or changes its colour.
 */
public final class FogControl {
    private final Nexora nx;
    private final Module fog;
    private double height = 70, rain, clock;
    private long timeOfDay = 6000;

    public FogControl(Nexora nx) {
        this.nx = nx;
        fog = nx.modules.get("fog");
    }

    /** Platforms call this each time the game sets up fog, which shows the hook is connected. */
    public boolean active() {
        nx.fogHooked = true;
        return fog.enabled && !nx.effectsPaused();
    }

    /** What the world looks like right now: camera height, rain strength 0..1, time of day, seconds. */
    public void conditions(double cameraY, float rainStrength, long time, double seconds) {
        height = cameraY; rain = Math.max(0, Math.min(1, rainStrength)); timeOfDay = time; clock = seconds;
    }

    /** How much closer the fog is pulled right now, from 0.35 to 1. */
    double scale() {
        double s = 1;
        if (fog.on("valley")) {
            // Thickest at and below the chosen height, easing off over 24 blocks above it.
            double up = Math.max(0, Math.min(1, (height - fog.num("level")) / 24));
            up = up * up * (3 - 2 * up);
            s *= fog.num("valley_thickness") + (1 - fog.num("valley_thickness")) * up;
        }
        if (fog.on("rain")) s *= 1 - rain * fog.num("rain_amount");
        // A slow swell in and out, never beyond the chosen distance.
        double breathe = fog.num("breathing");
        if (breathe > 0) s *= 1 - breathe * (0.5 + 0.5 * Math.sin(clock * 0.35));
        return Math.max(0.35, s);
    }

    private float wantedEnd() { return (float) (fog.num("distance") * scale()); }

    /** Where fog is complete, in blocks. Never beyond where the game's own fog was complete. */
    public float end(float gameEnd) { return Math.min(gameEnd, Math.max(6, wantedEnd())); }

    /** Where fog begins. Softer fog begins closer to you and builds up more gradually. */
    public float start(float gameStart, float gameEnd) {
        float end = end(gameEnd);
        return Math.min(Math.min(gameStart, end - 1), end * (1 - (float) fog.num("softness")));
    }

    /** 1 at sunrise and sunset, falling to 0 within about a minute of game time either side. */
    static double duskWeight(long time) {
        double t = ((time % 24000) + 24000) % 24000;
        return Math.max(glow(t, 12800), Math.max(glow(t, 23400), glow(t + 24000, 23400)));
    }

    private static double glow(double t, double centre) { return Math.max(0, 1 - Math.abs(t - centre) / 1300.0); }

    /** Blends the game's fog colour towards the chosen one. Channels are 0..1. */
    public float[] color(float red, float green, float blue, float ambient) {
        float light = Math.max(0, Math.min(1, ambient));
        int tint = fog.color("color", nx.prefs.accentColor());
        if (fog.on("night_color")) tint = mixRgb(fog.color("night", nx.prefs.accentColor()), tint, Math.max(0, Math.min(1, (light - 0.2f) / 0.6f)));
        if (fog.on("dusk")) tint = mixRgb(tint, fog.color("dusk_color", nx.prefs.accentColor()), duskWeight(timeOfDay) * 0.85);
        float mix = (float) fog.num("strength");
        // At night the fog darkens with the world instead of glowing, unless it has its own night colour.
        float shade = fog.on("dim") && !fog.on("night_color") ? 0.18f + 0.82f * light : 1;
        // Rain greys and dims it a little.
        float grey = fog.on("rain") ? (float) (rain * 0.35) : 0;
        float r = (tint >> 16 & 255) / 255f, g = (tint >> 8 & 255) / 255f, b = (tint & 255) / 255f;
        float mean = (r + g + b) / 3;
        float wet = 1 - grey * 0.4f;
        r = (r + (mean - r) * grey) * shade * wet; g = (g + (mean - g) * grey) * shade * wet; b = (b + (mean - b) * grey) * shade * wet;
        return new float[]{red + (r - red) * mix, green + (g - green) * mix, blue + (b - blue) * mix};
    }

    private static int mixRgb(int a, int b, double t) {
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }
}
