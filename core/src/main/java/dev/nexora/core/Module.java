package dev.nexora.core;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

public class Module {
    public final String id, name, description;
    public final Category category;
    public final List<Setting> settings = new ArrayList<>();
    public final Setting.Bind bind = new Setting.Bind("bind", "Keybind", -1);
    public boolean enabled;
    private final boolean defaultEnabled;

    public Module(String id, String name, String description, Category category, boolean defaultEnabled) {
        this.id = id; this.name = name; this.description = description; this.category = category;
        this.enabled = this.defaultEnabled = defaultEnabled;
    }

    public <S extends Setting> S add(S s) { settings.add(s); return s; }

    public Setting setting(String sid) {
        for (Setting s : settings) if (s.id.equals(sid)) return s;
        throw new IllegalArgumentException(id + " has no setting " + sid);
    }
    public boolean on(String sid) { return ((Setting.Toggle) setting(sid)).value; }
    public double num(String sid) { return ((Setting.Slider) setting(sid)).get(); }
    public String pick(String sid) { return ((Setting.Choice) setting(sid)).value; }
    public int color(String sid, int accent) { return ((Setting.Tint) setting(sid)).resolve(accent); }

    public JsonObject save() {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.add("bind", bind.save());
        for (Setting s : settings) o.add(s.id, s.save());
        return o;
    }

    public void load(JsonObject o) {
        com.google.gson.JsonElement e = o.get("enabled");
        if (e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) enabled = e.getAsBoolean();
        bind.load(o.get("bind"));
        for (Setting s : settings) s.load(o.get(s.id));
    }

    public void reset() {
        enabled = defaultEnabled;
        bind.reset();
        settings.forEach(Setting::reset);
    }
}
