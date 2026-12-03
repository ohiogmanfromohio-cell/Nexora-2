package dev.nexora.core.fx;

/** The same sun position the game uses, plus a rough "how bright does it look here" value. */
public final class SkyMath {
    private SkyMath() { }

    /** 0 is noon, 0.5 is midnight. */
    public static float celestialAngle(long timeOfDay, float partial) {
        double f = ((timeOfDay % 24000L) + partial) / 24000.0 - 0.25;
        f -= Math.floor(f);
        double eased = 1 - (Math.cos(f * Math.PI) + 1) / 2;
        return (float) (f + (eased - f) / 3);
    }

    /** 1 in daylight, 0.2 at night. */
    public static float dayFactor(float angle) {
        return 0.2f + 0.8f * clamp((float) Math.cos(angle * Math.PI * 2) * 2 + 0.5f);
    }

    /** Brightness 0..1 from the two vanilla light levels (0..15). */
    public static float ambient(int skyLight, int blockLight, long timeOfDay) {
        return clamp(Math.max(blockLight / 15f, skyLight / 15f * dayFactor(celestialAngle(timeOfDay, 0))));
    }

    static float clamp(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
}
