package dev.nexora.core;

import java.util.Arrays;
import java.util.List;

/** Client-wide preferences, stored per profile. */
public final class Preferences {
    public static final String[] ACCENT_NAMES = {"Purple", "Blue", "Cyan", "Green", "Yellow", "Orange", "Red", "Pink"};
    private static final int[] ACCENTS = {0xFF8B7CFF, 0xFF4D8DFF, 0xFF27C8E8, 0xFF3DD68C, 0xFFF2C94C, 0xFFFF9447, 0xFFFF5D6C, 0xFFFF6FB5};

    public final Setting.Choice language = new Setting.Choice("language", "Language", "English", "English", "Español", "Русский");
    public final Setting.Choice accent = new Setting.Choice("accent", "Accent color", "Purple", ACCENT_NAMES);
    public final Setting.Choice theme = new Setting.Choice("theme", "Theme", "Midnight", "Midnight", "Graphite", "Obsidian");
    public final Setting.Choice uiScale = new Setting.Choice("uiScale", "UI scale", "Normal", "Small", "Normal", "Large", "Extra Large");
    public final Setting.Toggle blur = new Setting.Toggle("blur", "Background blur", true);
    public final Setting.Toggle sounds = new Setting.Toggle("sounds", "UI sounds", true);
    public final Setting.Slider volume = new Setting.Slider("volume", "Volume", 0.5, 0, 1, 0.05);
    public final Setting.Bind guiKey = new Setting.Bind("guiKey", "Open / close NEXORA", Keys.RIGHT_SHIFT);
    public final Setting.Bind editorKey = new Setting.Bind("editorKey", "Open HUD editor", Keys.RIGHT_CONTROL);

    public final List<Setting> all = Arrays.asList(language, accent, theme, uiScale, blur, sounds, volume, guiKey, editorKey);

    public static int accentByName(String n) {
        for (int i = 0; i < ACCENT_NAMES.length; i++) if (ACCENT_NAMES[i].equals(n)) return ACCENTS[i];
        return ACCENTS[0];
    }
    public int accentColor() { return accentByName(accent.value); }

    public float scaleFactor() {
        String size = uiScale.value;
        return size.equals("Small") ? 0.85f : size.equals("Large") ? 1.15f : size.equals("Extra Large") ? 1.3f : 1f;
    }

    /** {window, sidebar, card, raised, border} */
    public int[] surfaces() {
        if (theme.value.equals("Graphite")) return new int[]{0xF21A1B1E, 0xF2141517, 0xE6232529, 0xFF2E3035, 0x1CFFFFFF};
        if (theme.value.equals("Obsidian")) return new int[]{0xF5050506, 0xF5000000, 0xE60E0E11, 0xFF19191E, 0x18FFFFFF};
        return new int[]{0xF20F1118, 0xF20A0C12, 0xE6171A23, 0xFF222634, 0x17FFFFFF};
    }
}
