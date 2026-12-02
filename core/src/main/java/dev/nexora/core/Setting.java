package dev.nexora.core;

import java.util.Arrays;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.function.BooleanSupplier;

/** A persisted, user-editable value. Invalid JSON input is ignored or clamped, never fatal. */
public abstract class Setting {
    public final String id;
    public final String name;
    private BooleanSupplier visible = () -> true;

    protected Setting(String id, String name) { this.id = id; this.name = name; }

    public boolean isVisible() { return visible.getAsBoolean(); }
    public Setting visibleWhen(BooleanSupplier s) { visible = s; return this; }

    public abstract JsonElement save();
    public abstract void load(JsonElement e);
    public abstract void reset();

    private static JsonPrimitive primitive(JsonElement e) {
        return e != null && e.isJsonPrimitive() ? e.getAsJsonPrimitive() : null;
    }

    public static final class Toggle extends Setting {
        private final boolean def;
        public boolean value;
        public Toggle(String id, String name, boolean def) { super(id, name); this.def = this.value = def; }
        public JsonElement save() { return new JsonPrimitive(value); }
        public void load(JsonElement e) { JsonPrimitive p = primitive(e); if (p != null && p.isBoolean()) value = p.getAsBoolean(); }
        public void reset() { value = def; }
    }

    public static final class Slider extends Setting {
        public final double min, max, step;
        private final double def;
        private double value;
        public Slider(String id, String name, double def, double min, double max, double step) {
            super(id, name);
            this.min = min; this.max = max; this.step = step; this.def = def; this.value = def;
        }
        public double get() { return value; }
        public float f() { return (float) value; }
        public void set(double v) {
            if (!Double.isFinite(v)) return;
            double snapped = min + Math.round((v - min) / step) * step;
            value = Math.max(min, Math.min(max, snapped));
        }
        public double fraction() { return (value - min) / (max - min); }
        public String display() { return step >= 1 ? Long.toString(Math.round(value)) : String.format(java.util.Locale.ROOT, "%.2f", value); }
        public JsonElement save() { return new JsonPrimitive(value); }
        public void load(JsonElement e) { JsonPrimitive p = primitive(e); if (p != null && p.isNumber()) set(p.getAsDouble()); }
        public void reset() { value = def; }
    }

    public static final class Choice extends Setting {
        public final List<String> options;
        private final String def;
        public String value;
        public Choice(String id, String name, String def, String... options) {
            super(id, name);
            this.options = Arrays.asList(options.clone()); this.def = this.value = def;
        }
        public boolean is(String s) { return value.equals(s); }
        public JsonElement save() { return new JsonPrimitive(value); }
        public void load(JsonElement e) { JsonPrimitive p = primitive(e); if (p != null && options.contains(p.getAsString())) value = p.getAsString(); }
        public void reset() { value = def; }
    }

    /** A small square drawing, such as a hand-made crosshair. Edited on its own page. */
    public static final class Pixels extends Setting {
        public final int size;
        private final boolean[] on;
        public Pixels(String id, String name, int size) {
            super(id, name);
            this.size = size; this.on = new boolean[size * size];
            visibleWhen(() -> false);
        }
        public boolean get(int x, int y) { return x >= 0 && y >= 0 && x < size && y < size && on[y * size + x]; }
        public void set(int x, int y, boolean v) { if (x >= 0 && y >= 0 && x < size && y < size) on[y * size + x] = v; }
        public boolean isEmpty() { for (boolean b : on) if (b) return false; return true; }
        public void copyFrom(Pixels other) { System.arraycopy(other.on, 0, on, 0, Math.min(on.length, other.on.length)); }
        public JsonElement save() {
            StringBuilder b = new StringBuilder();
            for (boolean v : on) b.append(v ? '1' : '0');
            return new JsonPrimitive(b.toString());
        }
        public void load(JsonElement e) {
            JsonPrimitive p = primitive(e);
            if (p == null || !p.isString() || !p.getAsString().matches("[01]{" + on.length + "}")) return;
            String s = p.getAsString();
            for (int i = 0; i < on.length; i++) on[i] = s.charAt(i) == '1';
        }
        public void reset() { Arrays.fill(on, false); }
    }

    /** RGB colour that either follows the theme accent or uses a custom value. */
    public static final class Tint extends Setting {
        public boolean followTheme = true;
        /** Slowly cycles through every hue; takes priority over the other two. */
        public boolean rainbow;
        public int rgb = 0xFFFFFF;
        private final boolean defFollow;
        private final int defRgb;
        public Tint(String id, String name) { super(id, name); defFollow = true; defRgb = 0xFFFFFF; }
        /** A colour that starts as the given custom value instead of following the theme. */
        public Tint(String id, String name, int rgb) {
            super(id, name);
            defFollow = false; defRgb = rgb;
            reset();
        }
        public int resolve(int accent) {
            if (rainbow) return rainbowAt(System.currentTimeMillis());
            return followTheme ? accent : (0xFF000000 | rgb);
        }
        /** One full trip round the colour wheel every twelve seconds. */
        public static int rainbowAt(long millis) {
            float hue = (millis % 12_000) / 12_000f * 6;
            float x = 1 - Math.abs(hue % 2 - 1);
            float r = hue < 1 || hue >= 5 ? 1 : hue < 2 || hue >= 4 ? x : 0;
            float g = hue >= 1 && hue < 3 ? 1 : hue < 1 ? x : hue < 4 ? x : 0;
            float b = hue >= 3 && hue < 5 ? 1 : hue >= 2 && hue < 3 ? x : hue >= 5 ? x : 0;
            // Softened a little so it is not harsh to look at.
            return 0xFF000000 | channel(r) << 16 | channel(g) << 8 | channel(b);
        }
        private static int channel(float v) { return Math.round(70 + 185 * v); }
        /** True while the player has not chosen anything else. */
        public boolean untouched() { return !rainbow && followTheme == defFollow && (defFollow || rgb == defRgb); }
        /** Picks one fixed colour. */
        public void use(int value) { rgb = value; followTheme = false; rainbow = false; }
        public JsonElement save() {
            return new JsonPrimitive(rainbow ? "rainbow" : followTheme ? "theme" : String.format("#%06X", rgb));
        }
        public void load(JsonElement e) {
            JsonPrimitive p = primitive(e);
            if (p == null) return;
            String s = p.getAsString();
            if (s.equals("rainbow")) rainbow = true;
            else if (s.equals("theme")) { followTheme = true; rainbow = false; }
            else if (s.matches("#[0-9a-fA-F]{6}")) use(Integer.parseInt(s.substring(1), 16));
        }
        public void reset() { followTheme = defFollow; rgb = defRgb; rainbow = false; }
    }

    /** GLFW key code; -1 means unbound. */
    public static final class Bind extends Setting {
        private final int def;
        public int key;
        public Bind(String id, String name, int def) { super(id, name); this.def = this.key = def; }
        public JsonElement save() { return new JsonPrimitive(key); }
        public void load(JsonElement e) {
            JsonPrimitive p = primitive(e);
            if (p != null && p.isNumber()) { int k = p.getAsInt(); if (k >= -1 && k <= 348) key = k; }
        }
        public void reset() { key = def; }
    }
}
