package dev.nexora.core;

import java.util.stream.Collectors;
import dev.nexora.core.hud.HudElement;
import java.util.ArrayList;
import java.util.List;

/** Registry of every module. Add new modules here. */
public final class Modules {
    private final List<Module> all = new ArrayList<>();

    public List<Module> all() { return all; }
    public List<Module> in(Category c) { return all.stream().filter(m -> m.category == c).collect(Collectors.toList()); }
    public Module get(String id) {
        for (Module m : all) if (m.id.equals(id)) return m;
        throw new IllegalArgumentException("Unknown module " + id);
    }
    public List<HudElement> hud() { return all.stream().filter(m -> m instanceof HudElement).map(m -> (HudElement) m).collect(Collectors.toList()); }
    public long enabledCount() { return all.stream().filter(m -> m.enabled).count(); }

    private Module module(String id, String name, String desc, Category c) {
        Module m = new Module(id, name, desc, c, false);
        all.add(m);
        return m;
    }
    private HudElement element(String id, String name, String desc, boolean on, float x, float y) {
        HudElement e = new HudElement(id, name, desc, on, x, y);
        all.add(e);
        return e;
    }
    private static Setting.Slider slider(String id, String name, double d, double min, double max, double step) {
        return new Setting.Slider(id, name, d, min, max, step);
    }
    private static Setting.Choice coin(String def) {
        return new Setting.Choice("coin", "Coin", def, "Mixed", "Bitcoin", "Litecoin");
    }
    private HudElement larp(String id, String name, String desc, float x, float y) {
        HudElement e = new HudElement(id, name, desc, Category.BITCOIN, false, x, y,
                new Setting.Tint("color", "Color", 0xF7931A));
        all.add(e);
        return e;
    }

    /** Everything on the Bitcoin Larp page. All money and mining figures there are made up. */
    private void bitcoinLarp() {
        Module m = module("coins", "Orbit Coins", "Spinning Bitcoin and Litecoin coins around you", Category.BITCOIN);
        m.add(coin("Mixed"));
        m.add(slider("amount", "Amount", 4, 1, 10, 1)); m.add(slider("size", "Coin size", 0.16, 0.08, 0.35, 0.01));
        m.add(slider("radius", "Orbit radius", 1.4, 0.8, 2.5, 0.1)); m.add(slider("height", "Height", 0.9, 0.2, 2.2, 0.1));
        m.add(slider("speed", "Spin speed", 1, 0, 3, 0.1));

        m = module("coin_crown", "Coin Crown", "A ring of small coins turning above your head", Category.BITCOIN);
        m.add(coin("Bitcoin"));
        m.add(slider("amount", "Amount", 6, 3, 12, 1)); m.add(slider("size", "Coin size", 0.09, 0.05, 0.16, 0.01));
        m.add(slider("speed", "Spin speed", 1, 0, 3, 0.1));

        m = module("coin_rain", "Coin Rain", "Coins falling slowly around you", Category.BITCOIN);
        m.add(coin("Mixed"));
        m.add(slider("amount", "Amount", 18, 4, 40, 1)); m.add(slider("radius", "Radius", 6, 3, 10, 1));
        m.add(slider("size", "Coin size", 0.11, 0.06, 0.25, 0.01)); m.add(slider("speed", "Fall speed", 1, 0.3, 2.5, 0.1));
        m.add(new Setting.Toggle("pump", "Double during fake pumps", true));

        m = module("coin_trail", "Coin Trail", "Drops spinning coins behind you as you move", Category.BITCOIN);
        m.add(coin("Bitcoin"));
        m.add(slider("size", "Coin size", 0.11, 0.06, 0.2, 0.01)); m.add(slider("spacing", "Spacing", 0.9, 0.5, 2.5, 0.1));

        m = module("coin_jump", "Jump Coins", "Coins pop outwards when you jump or land", Category.BITCOIN);
        m.add(coin("Mixed"));
        m.add(slider("amount", "Amount", 8, 4, 14, 1)); m.add(slider("size", "Coin size", 0.1, 0.06, 0.2, 0.01));
        m.add(new Setting.Toggle("jump", "On jump", true)); m.add(new Setting.Toggle("land", "On landing", true));

        m = module("coin_hits", "Coin Hits", "Coins fly out of entities you attack", Category.BITCOIN);
        m.add(coin("Mixed"));
        m.add(slider("amount", "Amount", 6, 3, 12, 1)); m.add(slider("size", "Coin size", 0.09, 0.05, 0.18, 0.01));

        m = module("coin_shower", "Coin Shower", "A fountain of coins when your target is eliminated", Category.BITCOIN);
        m.add(coin("Mixed"));
        m.add(slider("amount", "Amount", 16, 8, 32, 1)); m.add(slider("size", "Size", 1.2, 0.5, 2.5, 0.1));

        m = module("candles", "Candle Ring", "The pretend price chart circling you in 3D", Category.BITCOIN);
        m.add(slider("radius", "Radius", 1.8, 1, 3, 0.1)); m.add(slider("height", "Height", 0.2, 0, 1.8, 0.1));
        m.add(slider("speed", "Spin speed", 0.5, 0, 2, 0.1));

        HudElement e = larp("larp_wallet", "Fake Wallet", "A pretend balance and rank, always marked FAKE", 0.99f, 0.3f);
        e.add(new Setting.Choice("start", "Pretend balance", "21", "0.5", "21", "100", "1000"));
        e.add(new Setting.Toggle("value", "Pretend dollar value", true));
        e.add(new Setting.Toggle("rank", "Rank", true));

        larp("larp_ticker", "Fake Chart", "A made-up candle chart, always marked SIM", 0.99f, 0.47f)
                .add(new Setting.Toggle("chart", "Candles", true));

        larp("mining_rig", "Pretend Mining Rig", "Looks like mining. Mines nothing and uses no extra hardware", 0.99f, 0.66f)
                .add(slider("rigs", "Pretend rigs", 4, 1, 16, 1));

        larp("hodl_timer", "HODL Timer", "How long this play session has lasted", 0.5f, 0.12f);

        m = module("pay_day", "Pay Day Popups", "Pop-ups for pretend earnings, always marked FAKE", Category.BITCOIN);
        m.add(new Setting.Toggle("kills", "On eliminations", true));
        m.add(new Setting.Toggle("random", "Surprise pay days", true));
        m.add(slider("every", "Seconds between surprises", 90, 30, 300, 15));
    }

    private static Setting.Tint tint() { return new Setting.Tint("color", "Color"); }

    public Modules() {
        Module m;
        m = module("hit_effects", "Hit Effects", "Bursts of light on entities you attack", Category.COMBAT);
        m.add(new Setting.Choice("style", "Style", "Burst", "Burst", "Ring", "Spiral"));
        m.add(tint()); m.add(slider("amount", "Amount", 18, 6, 48, 1)); m.add(slider("size", "Size", 0.8, 0.3, 2, 0.1));

        m = module("kill_effect", "Kill Effect", "Celebrates a target you hit being eliminated", Category.COMBAT);
        m.add(new Setting.Choice("style", "Style", "Pillar", "Pillar", "Nova"));
        m.add(tint()); m.add(slider("size", "Size", 1.2, 0.5, 2.5, 0.1));

        // On from the start, so the game's blocky hit particles are replaced without any setup.
        m = new Module("sword_fx", "Sword Particles", "Redraws critical, enchanted and sweep particles",
                Category.COMBAT, true);
        all.add(m);
        m.add(new Setting.Toggle("crit", "Critical hits", true));
        m.add(new Setting.Tint("critColor", "Critical color", 0xFFC247));
        m.add(new Setting.Toggle("enchant", "Enchanted hits", true));
        m.add(new Setting.Tint("enchantColor", "Enchanted color", 0x63E6FF));
        m.add(new Setting.Toggle("sweep", "Sweep slash", true));
        m.add(new Setting.Tint("sweepColor", "Sweep color"));
        m.add(new Setting.Toggle("hearts", "Hide damage hearts", true));
        m.add(slider("size", "Size", 1, 0.5, 2, 0.1));

        m = module("hit_marker", "Hit Marker", "Brief crosshair flash when you attack", Category.COMBAT);
        m.add(tint()); m.add(slider("size", "Size", 7, 4, 16, 1)); m.add(slider("duration", "Duration (ms)", 220, 80, 600, 20));

        m = module("jump_circles", "Jump Circles", "Circles on the ground when you jump or land", Category.MOVEMENT);
        m.add(new Setting.Choice("style", "Style", "Ring", "Ring", "Double", "Ripple", "Arcs"));
        m.add(tint()); m.add(slider("size", "Size", 1.2, 0.5, 3, 0.1)); m.add(slider("speed", "Animation speed", 1, 0.4, 2.5, 0.1));
        m.add(new Setting.Toggle("jump", "On jump", true)); m.add(new Setting.Toggle("land", "On landing", true));

        m = module("motion_trail", "Motion Trail", "A smooth ribbon of light behind your character", Category.MOVEMENT);
        m.add(new Setting.Choice("style", "Style", "Ribbon", "Ribbon", "Lines"));
        m.add(tint()); m.add(slider("size", "Size", 0.7, 0.3, 2, 0.1));

        m = module("fps_boost", "FPS Boost (Potato Mode)", "Lowers video settings; restores them when off", Category.VISUALS);
        m.add(slider("distance", "Render distance (max)", 6, 2, 12, 1));
        m.add(new Setting.Toggle("uncap", "VSync off, no FPS limit", true));
        m.add(new Setting.Toggle("details", "Less world detail", true));
        m.add(new Setting.Toggle("particles", "Minimal particles", true));
        m.add(new Setting.Toggle("graphics", "Fast graphics", true));
        m.add(new Setting.Toggle("lighting", "Smooth lighting off", true));
        m.add(new Setting.Toggle("shadows", "Entity shadows off", true));
        m.add(new Setting.Toggle("clouds", "Clouds off", true));
        m.add(new Setting.Toggle("effects", "Pause NEXORA effects", true));

        m = module("drift", "Drift", "Wireframe shapes and motes floating in the world", Category.VISUALS);
        m.add(new Setting.Choice("shape", "Shape", "Mixed", "Mixed", "Cubes", "Diamonds", "Motes"));
        m.add(tint()); m.add(slider("amount", "Amount", 9, 1, 24, 1)); m.add(slider("radius", "Radius", 7, 3, 14, 1));

        m = module("bloom", "Bloom", "Soft glow around the HUD, dimmed in the dark", Category.VISUALS);
        m.add(tint()); m.add(slider("intensity", "Intensity", 0.4, 0.1, 1, 0.05)); m.add(new Setting.Toggle("hud", "HUD halo", true));
        m.add(slider("night", "Night strength", 0.25, 0, 1, 0.05)); m.add(new Setting.Toggle("edge", "Screen edge glow", false));

        m = module("glow", "Glow", "Cosmetic aura around your own character", Category.PLAYER);
        m.add(new Setting.Choice("style", "Style", "Orbs", "Orbs", "Rings", "Helix"));
        m.add(tint()); m.add(slider("density", "Density", 3, 1, 10, 1)); m.add(slider("radius", "Radius", 0.7, 0.4, 1.5, 0.1));

        m = module("blade", "Blade Cosmetics", "Swing trail while holding a sword", Category.PLAYER);
        m.add(new Setting.Choice("style", "Style", "Arc", "Arc", "Sparks")); m.add(tint());
        m.add(slider("size", "Size", 0.7, 0.3, 1.5, 0.1));

        m = module("sky", "Aurora Sky", "Aurora curtains up in the sky", Category.WORLD);
        m.add(new Setting.Choice("preset", "Preset", "Aurora", "Aurora", "Dusk", "Nebula", "Custom"));
        Setting.Choice preset = (Setting.Choice) m.setting("preset");
        m.add(tint()).visibleWhen(() -> preset.is("Custom"));
        m.add(slider("intensity", "Intensity", 0.6, 0.1, 1, 0.05)); m.add(slider("speed", "Animation speed", 1, 0, 3, 0.1));

        m = module("weather", "Weather", "Minecraft's own rain or snow, only for you", Category.WORLD);
        m.add(new Setting.Choice("type", "Type", "Snow", "Rain", "Snow"));
        m.add(slider("intensity", "Intensity", 0.8, 0.2, 1, 0.05)); m.add(slider("radius", "Radius", 8, 4, 10, 1));

        m = module("no_clouds", "Turn Off Clouds", "Hides Minecraft's clouds", Category.WORLD);

        m = module("sun_rays", "Sun Rays", "Light beams fanning out from the sun", Category.WORLD);
        m.add(new Setting.Tint("ray_color", "Color", 0xFFDF9E)); m.add(slider("intensity", "Intensity", 0.5, 0.1, 1, 0.05));

        m = module("mist", "Mist", "Low haze drifting around you", Category.WORLD);
        m.add(new Setting.Tint("haze_color", "Color", 0xC4CEDC)); m.add(slider("intensity", "Intensity", 0.35, 0.1, 0.8, 0.05));
        m.add(slider("blocks", "Height (blocks)", 3, 1, 8, 0.5));

        m = module("crosshair", "Crosshair", "Replaces the vanilla crosshair with your own", Category.CROSSHAIR);
        m.add(new Setting.Choice("style", "Style", "Gap", Crosshairs.names()));
        for (int i = 1; i <= Crosshairs.CUSTOM_SLOTS; i++)
            m.add(new Setting.Pixels("custom" + i, "Custom " + i, Crosshairs.SIZE));
        m.add(new Setting.Tint("color", "Color", 0xFFFFFF));
        m.add(slider("scale", "Pixel size", 2, 1, 6, 1)); m.add(slider("opacity", "Opacity", 1, 0.2, 1, 0.05));
        m.add(new Setting.Toggle("outline", "Dark outline", true));
        m.add(new Setting.Toggle("indicator", "Attack cooldown bar", true));

        element("fps", "FPS", "Frames per second", true, 0.01f, 0.02f);
        element("ping", "Ping", "Connection latency", true, 0.01f, 0.09f);
        element("cps", "CPS", "Left and right clicks per second", true, 0.01f, 0.16f);
        element("coords", "Coordinates", "Your X, Y and Z position", true, 0.01f, 0.23f)
                .add(new Setting.Toggle("decimals", "Decimals", false));
        HudElement k = element("keystrokes", "Keystrokes", "Animated movement keys and mouse buttons", true, 0.01f, 0.75f);
        k.add(new Setting.Toggle("space", "Space bar", true));
        k.add(new Setting.Toggle("sprint", "Sprint indicator", false));
        k.add(new Setting.Toggle("sneak", "Sneak indicator", false));
        k.add(new Setting.Toggle("clicks", "CPS on mouse buttons", true));
        // Starts in a familiar music green; it can be changed or set to follow the theme.
        HudElement music = new HudElement("spotify", "Spotify", "The song playing in your Spotify app", false,
                0.5f, 0.02f, new Setting.Tint("color", "Color", 0x1ED760));
        all.add(music);
        music.add(new Setting.Toggle("cover", "Album cover", true));
        music.add(new Setting.Toggle("artist", "Artist", true));
        music.add(new Setting.Toggle("progress", "Progress bar", true));
        music.add(new Setting.Toggle("bars", "Moving bars", true));
        music.add(new Setting.Toggle("hide", "Hide when nothing plays", false));

        HudElement p = element("player_hud", "Player HUD", "Your avatar and selected details", false, 0.99f, 0.02f);
        p.add(new Setting.Toggle("health", "Health", true));
        p.add(new Setting.Toggle("ping_line", "Ping", true));
        p.add(new Setting.Toggle("facing", "Facing", true));

        bitcoinLarp();
    }
}
