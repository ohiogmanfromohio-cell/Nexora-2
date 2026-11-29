package dev.nexora.core.fx;

/** Hides the game's own weather while NEXORA's is showing, then puts it back. Client side only. */
public final class WeatherSuppressor {
    public interface Rain {
        float get();
        void set(float strength);
    }

    private boolean active;
    private float saved;

    public void tick(boolean suppress, Rain rain) {
        if (suppress) {
            float now = rain.get();
            // A non-zero value while active means the server sent a newer one.
            if (!active || now != 0) saved = now;
            active = true;
            rain.set(0);
        } else if (active) {
            if (rain.get() == 0) rain.set(saved);
            active = false;
        }
    }

    /** Call when the world changes: the saved value belongs to the old world. */
    public void forget() { active = false; }
}
