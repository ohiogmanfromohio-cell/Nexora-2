package dev.nexora.core;

/** The ready-made crosshairs, as 15 x 15 pixel drawings. */
public final class Crosshairs {
    public static final int SIZE = 15, CUSTOM_SLOTS = 3;
    private static final int MID = SIZE / 2;
    public static final String[] PRESETS = {"Classic", "Gap", "Small", "Dot", "Dot Cross", "Circle", "Circle Dot",
            "T-Shape", "Chevron", "X", "Box", "Brackets"};

    private Crosshairs() { }

    /** Presets followed by the player's own slots. */
    public static String[] names() {
        String[] all = new String[PRESETS.length + CUSTOM_SLOTS];
        System.arraycopy(PRESETS, 0, all, 0, PRESETS.length);
        for (int i = 0; i < CUSTOM_SLOTS; i++) all[PRESETS.length + i] = "Custom " + (i + 1);
        return all;
    }

    /** 1..3 for a custom slot, 0 for a preset. */
    public static int slot(String name) {
        return name.startsWith("Custom ") ? name.charAt(name.length() - 1) - '0' : 0;
    }

    /** The drawing for any style name, taken from the module's saved slots for custom ones. */
    public static Setting.Pixels pixels(Module crosshair, String name) {
        int slot = slot(name);
        return slot > 0 ? (Setting.Pixels) crosshair.setting("custom" + slot) : preset(name);
    }

    public static Setting.Pixels preset(String name) {
        Setting.Pixels p = new Setting.Pixels("preset", name, SIZE);
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) p.set(x, y, lit(name, x - MID, y - MID));
        return p;
    }

    private static boolean lit(String name, int x, int y) {
        int ax = Math.abs(x), ay = Math.abs(y), far = Math.max(ax, ay), near = Math.min(ax, ay);
        boolean line = near == 0;
        double r = Math.sqrt(x * x + y * y);
        switch (name) {
            case "Classic": return line && far <= 4;
            case "Gap": return line && far >= 2 && far <= 5;
            case "Small": return line && far >= 1 && far <= 2;
            case "Dot": return far <= 1;
            case "Dot Cross": return far == 0 || (line && far >= 3 && far <= 5);
            case "Circle": return r > 4.5 && r <= 5.5;
            case "Circle Dot": return far == 0 || (r > 4.5 && r <= 5.5);
            case "T-Shape": return line && far >= 2 && far <= 5 && y >= 0;
            case "Chevron": return y >= 0 && y <= 4 && ax == y;
            case "X": return ax == ay && ax >= 2 && ax <= 5;
            case "Box": return far == 0 || far == 4;
            case "Brackets": return far == 0 || (ax == 5 && ay <= 4) || (ay == 4 && ax >= 3 && ax <= 5);
            default: return false;
        }
    }
}
