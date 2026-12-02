package dev.nexora.core;

import java.util.Arrays;
import java.util.List;

/** Client-wide preferences, stored per profile. */
public final class Preferences {
    public static final String[] ACCENT_NAMES = {"Purple", "Blue", "Cyan", "Green", "Yellow", "Orange", "Red", "Pink", "Bitcoin"};
    private static final int[] ACCENTS = {0xFF8B7CFF, 0xFF4D8DFF, 0xFF27C8E8, 0xFF3DD68C, 0xFFF2C94C, 0xFFFF9447, 0xFFFF5D6C, 0xFFFF6FB5, 0xFFF7931A};

    public final Setting.Choice language = new Setting.Choice("language", "Language", "English", "English", "Español", "Русский");
    public final Setting.Choice accent = new Setting.Choice("accent", "Accent color", "Purple", ACCENT_NAMES);
    /** Colour of the menu's own controls. Kept apart from the accent, which also colours effects. */
    public final Setting.Choice menuColor = new Setting.Choice("menuColor", "Menu color", "White", "White", "Bitcoin", "Match accent");
    public final Setting.Choice theme = new Setting.Choice("theme", "Theme", "Midnight", "Midnight", "Graphite", "Obsidian");
    public final Setting.Choice uiScale = new Setting.Choice("uiScale", "UI scale", "Normal", "Small", "Normal", "Large", "Extra Large");
    public final Setting.Toggle blur = new Setting.Toggle("blur", "Background blur", true);
    public final Setting.Toggle sounds = new Setting.Toggle("sounds", "UI sounds", true);
    public final Setting.Slider volume = new Setting.Slider("volume", "Volume", 0.5, 0, 1, 0.05);
    /** Off by default, so debug tools such as hitboxes never take the HUD away. */
    public final Setting.Toggle hideOnF3 = new Setting.Toggle("hideOnF3", "Hide HUD under F3 text", false);
    public final Setting.Bind guiKey = new Setting.Bind("guiKey", "Open / close NEXORA", Keys.RIGHT_SHIFT);
    public final Setting.Bind editorKey = new Setting.Bind("editorKey", "Open HUD editor", Keys.RIGHT_CONTROL);

    public final List<Setting> all = Arrays.asList(language, accent, menuColor, theme, uiScale, blur, sounds, volume, hideOnF3, guiKey, editorKey);

    public static int accentByName(String n) {
        for (int i = 0; i < ACCENT_NAMES.length; i++) if (ACCENT_NAMES[i].equals(n)) return ACCENTS[i];
        return ACCENTS[0];
    }
    public int accentColor() { return accentByName(accent.value); }

    public int menuAccent() {
        return menuColor.value.equals("Bitcoin") ? 0xFFF7931A : menuColor.value.equals("Match accent") ? accentColor() : 0xFFE9E7E1;
    }

    public float scaleFactor() {
        String size = uiScale.value;
        return size.equals("Small") ? 0.85f : size.equals("Large") ? 1.15f : size.equals("Extra Large") ? 1.3f : 1f;
    }

    /** {window, side bar, panel, raised, border} */
    public int[] surfaces() {
        if (theme.value.equals("Graphite")) return new int[]{0xF51F2022, 0xF5191A1C, 0xFF252628, 0xFF313235, 0xFF37383C};
        if (theme.value.equals("Obsidian")) return new int[]{0xF7060606, 0xF7000000, 0xFF0D0D0E, 0xFF1A1A1C, 0xFF222224};
        return new int[]{0xF5131416, 0xF50E0F11, 0xFF191A1D, 0xFF25262A, 0xFF2A2B30};
    }
}
