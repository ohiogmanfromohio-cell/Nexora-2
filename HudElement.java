package dev.nexora.core.hud;

import com.google.gson.JsonObject;
import dev.nexora.core.Category;
import dev.nexora.core.Module;
import dev.nexora.core.Setting;

/** A module drawn on the HUD. Position is a 0..1 fraction of free screen space, so it survives resizing. */
public final class HudElement extends Module {
    public final Setting.Slider scale, opacity;
    public final Setting.Toggle background;
    public final Setting.Choice style;
    public final Setting.Tint text;
    public final Setting.Tint tint;
    public float fx, fy;
    private final float defX, defY;
    /** Last drawn bounds in HUD units, used by the editor for hit testing. */
    public float lastX, lastY, lastW, lastH;

    public HudElement(String id, String name, String description, boolean enabled, float x, float y) {
        this(id, name, description, enabled, x, y, new Setting.Tint("color", "Color"));
    }

    public HudElement(String id, String name, String description, boolean enabled, float x, float y, Setting.Tint colour) {
        this(id, name, description, Category.HUD, enabled, x, y, colour);
    }

    public HudElement(String id, String name, String description, Category category, boolean enabled, float x, float y,
                      Setting.Tint colour) {
        super(id, name, description, category, enabled);
        fx = defX = x; fy = defY = y;
        style = add(new Setting.Choice("panel", "Panel style", "Card", "Card", "Pill", "Outline", "Accent bar", "Gradient"));
        scale = add(new Setting.Slider("scale", "Scale", 1, 0.5, 2.5, 0.05));
        opacity = add(new Setting.Slider("opacity", "Opacity", 0.9, 0.15, 1, 0.05));
        background = add(new Setting.Toggle("background", "Background", true));
        tint = add(colour);
        text = add(new Setting.Tint("text_color", "Text color", 0xF0F2F8));
        style.visibleWhen(() -> background.value);
    }

    public void setPosition(float x, float y) { fx = clamp(x); fy = clamp(y); }
    private static float clamp(float v) { return Float.isFinite(v) ? Math.max(0, Math.min(1, v)) : 0; }

    @Override public JsonObject save() {
        JsonObject o = super.save();
        o.addProperty("x", fx);
        o.addProperty("y", fy);
        return o;
    }

    @Override public void load(JsonObject o) {
        super.load(o);
        com.google.gson.JsonElement x = o.get("x"), y = o.get("y");
        if (x != null && y != null && x.isJsonPrimitive() && y.isJsonPrimitive()
                && x.getAsJsonPrimitive().isNumber() && y.getAsJsonPrimitive().isNumber()) {
            setPosition(x.getAsFloat(), y.getAsFloat());
        }
    }

    @Override public void reset() { super.reset(); fx = defX; fy = defY; }
}
