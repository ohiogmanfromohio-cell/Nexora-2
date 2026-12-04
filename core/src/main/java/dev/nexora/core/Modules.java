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

        m = module("btc_moon", "To The Moon", "A Bitcoin moon in the sky with a rocket", Category.BITCOIN);
        m.add(slider("size", "Size", 1, 0.5, 2, 0.1)); m.add(new Setting.Toggle("rocket", "Rocket", true));

        m = module("laser_eyes", "Laser Eyes", "The meme: short beams from your eyes, seen in third person", Category.BITCOIN);
        m.add(new Setting.Tint("color", "Color", 0xFF2B2B)); m.add(slider("length", "Length", 1.4, 0.5, 3, 0.1));

        larp("fear_greed", "Fear & Greed Meter", "A made-up market mood gauge", 0.5f, 0.2f);
        larp("halving", "Halving Countdown", "A pretend countdown to the reward being cut in half", 0.01f, 0.4f);
        larp("larp_news", "Fake News Ticker", "Silly made-up headlines, always marked SIM", 0.5f, 0.88f);
        larp("pizza_index", "Pizza Index", "Your fake coins in pizzas at the famous 2010 price", 0.01f, 0.52f);

        m = module("pay_day", "Pay Day Popups", "Pop-ups for pretend earnings, always marked FAKE", Category.BITCOIN);
        m.add(new Setting.Toggle("kills", "On eliminations", true));
        m.add(new Setting.Toggle("random", "Surprise pay days", true));
        m.add(slider("every", "Seconds between surprises", 90, 30, 300, 15));
        m.add(new Setting.Toggle("alerts", "Fake market alerts", true));
    }

    /**
     * A restyle of the F3+B boxes. It shows what that debug view shows and no more: true size, hidden
     * behind walls, nothing invisible, and no colour that reacts to reach or aim.
     */
    private void hitboxes() {
        Module m = module("hitboxes", "Custom Hitboxes", "Styled outlines at true size, hidden behind walls",
                Category.VISUALS);
        m.add(new Setting.Choice("style", "Style", "Box", "Box", "Corners", "Dashed", "Footprint"));
        Setting.Toggle byType = new Setting.Toggle("by_type", "Color by type", false);
        m.add(new Setting.Tint("color", "Color", 0xFFFFFF)).visibleWhen(() -> !byType.value);
        m.add(byType);
        String[][] kinds = {{"player_color", "Player color"}, {"hostile_color", "Hostile mob color"},
                {"passive_color", "Passive mob color"}, {"item_color", "Item color"},
                {"projectile_color", "Projectile color"}, {"other_color", "Other color"}};
        int[] defaults = {0x4DC3FF, 0xFF5566, 0x5BE08A, 0xF2C94C, 0xC58CFF, 0xB4B9CA};
        for (int i = 0; i < kinds.length; i++)
            m.add(new Setting.Tint(kinds[i][0], kinds[i][1], defaults[i])).visibleWhen(() -> byType.value);
        twoTone(m, 0xFF6FB5);
        m.add(slider("thickness", "Thickness", 1, 0.4, 4, 0.2));
        m.add(slider("opacity", "Opacity", 0.9, 0.1, 1, 0.05));
        m.add(new Setting.Toggle("glow", "Glow", false));
        Setting.Toggle fill = m.add(new Setting.Toggle("fill", "Filled sides", false));
        m.add(slider("fill_strength", "Fill strength", 0.12, 0.04, 0.35, 0.01)).visibleWhen(() -> fill.value);
        m.add(new Setting.Toggle("pulse", "Pulse", false));
        Setting.Toggle eye = m.add(new Setting.Toggle("eye", "Eye height line", false));
        m.add(new Setting.Tint("eye_color", "Eye line color", 0xFF4444)).visibleWhen(() -> eye.value);
        Setting.Toggle look = m.add(new Setting.Toggle("look", "Look direction line", false));
        m.add(new Setting.Tint("look_color", "Look line color", 0x4477FF)).visibleWhen(() -> look.value);
        m.add(slider("look_length", "Look line length", 1.5, 0.5, 2, 0.1)).visibleWhen(() -> look.value);
        m.add(new Setting.Toggle("players", "Show players", true));
        m.add(new Setting.Toggle("hostile", "Show hostile mobs", true));
        m.add(new Setting.Toggle("passive", "Show passive mobs", true));
        m.add(new Setting.Toggle("items", "Show dropped items", false));
        m.add(new Setting.Toggle("projectiles", "Show projectiles", false));
        m.add(new Setting.Toggle("others", "Show other entities", false));
        m.add(new Setting.Toggle("self", "Show your own (not in first person)", true));
        m.add(slider("distance", "Distance (blocks)", 32, 8, 64, 4));
    }

    /** The 0.6.4 batch: sky, ground and screen visuals. All of them are decoration; none show anything hidden. */
    private void visuals064() {
        Module m = module("rainbow", "Rainbow", "A rainbow arching across the sky opposite the sun", Category.WORLD);
        m.add(slider("intensity", "Intensity", 0.7, 0.2, 1, 0.05)); m.add(slider("width", "Band width", 1, 0.6, 2, 0.1));
        m.add(new Setting.Toggle("second", "Faint second rainbow", true));
        m.add(new Setting.Toggle("low_sun", "Only while the sun is low", true));

        m = module("milky_way", "Milky Way", "A glowing band of stars and dust across the night sky", Category.WORLD);
        m.add(new Setting.Tint("color", "Color", 0xB9A7FF)); twoTone(m, 0xFF9ADA);
        m.add(slider("density", "Density", 1, 0.4, 2, 0.1)); m.add(slider("tilt", "Tilt", 0.55, 0, 1, 0.05));
        m.add(slider("brightness", "Brightness", 0.8, 0.2, 1, 0.05));

        m = module("sky_planet", "Sky Planet", "A large planet hanging in the sky", Category.WORLD);
        m.add(new Setting.Choice("style", "Planet", "Ringed giant", "Ringed giant", "Blue world", "Red world", "Violet giant", "Ice world"));
        Setting.Toggle own = m.add(new Setting.Toggle("own", "Use my own color", false));
        m.add(new Setting.Tint("color", "Color")).visibleWhen(() -> own.value);
        m.add(slider("size", "Size", 1, 0.4, 2.2, 0.1)); m.add(slider("height", "Height in the sky", 0.38, 0.12, 0.8, 0.02));
        m.add(slider("direction", "Direction", 135, 0, 355, 5));
        m.add(new Setting.Toggle("day", "Faintly visible by day", true));

        m = module("dust_motes", "Dust Motes", "Tiny specks drifting in the air, thicker underground", Category.WORLD);
        m.add(new Setting.Tint("color", "Color", 0xFFE9C2)); twoTone(m, 0xBFD8FF);
        m.add(slider("amount", "Amount", 60, 15, 160, 5)); m.add(slider("size", "Size", 1, 0.5, 2, 0.1));
        m.add(slider("speed", "Drift speed", 1, 0.2, 2.5, 0.1));
        m.add(new Setting.Toggle("deep", "Denser underground", true));

        m = module("bubbles", "Bubbles", "Soap bubbles floating up and popping around you", Category.WORLD);
        Setting.Toggle shimmer = m.add(new Setting.Toggle("rainbow", "Shimmering colors", true));
        m.add(new Setting.Tint("color", "Color", 0x9FE8FF)).visibleWhen(() -> !shimmer.value);
        m.add(slider("amount", "Amount", 14, 4, 30, 1)); m.add(slider("size", "Size", 1, 0.5, 2.2, 0.1));
        m.add(slider("speed", "Rise speed", 1, 0.3, 2.5, 0.1));

        m = module("footprints", "Footprints", "Prints that appear behind you and slowly fade", Category.PLAYER);
        m.add(new Setting.Choice("style", "Style", "Boots", "Boots", "Paws", "Dots", "Stars", "Hearts"));
        m.add(new Setting.Tint("color", "Color")); twoTone(m, 0xFF6FB5);
        m.add(slider("size", "Size", 1, 0.5, 2.5, 0.1)); m.add(slider("duration", "Lasts (seconds)", 5, 2, 15, 1));
        m.add(slider("spacing", "Spacing", 0.75, 0.4, 1.6, 0.05));
        m.add(new Setting.Toggle("glow", "Glow", true));

        m = module("sprint_dust", "Sprint Dust", "Little puffs kicked up while you sprint", Category.PLAYER);
        m.add(new Setting.Tint("color", "Color", 0xD8CDB8));
        m.add(slider("size", "Size", 1, 0.5, 2.5, 0.1)); m.add(slider("amount", "Puffs", 1, 0.5, 2, 0.1));
        m.add(new Setting.Toggle("sparkle", "Sparkles", false));

        m = module("ground_ring", "Ground Ring", "A decorated ring on the ground around you", Category.PLAYER);
        m.add(new Setting.Choice("style", "Style", "Ring", "Ring", "Double", "Runes", "Ripples", "Orbit", "Dashes"));
        m.add(new Setting.Tint("color", "Color")); twoTone(m, 0x27C8E8);
        m.add(slider("radius", "Radius", 1.2, 0.6, 3, 0.1)); m.add(slider("thickness", "Thickness", 1, 0.4, 2.5, 0.1));
        m.add(slider("speed", "Spin speed", 1, 0, 3, 0.1)); m.add(slider("opacity", "Opacity", 0.8, 0.2, 1, 0.05));

        m = module("block_outline", "Block Outline", "Restyles the outline around the block you look at", Category.VISUALS);
        m.add(new Setting.Choice("style", "Style", "Box", "Box", "Corners", "Dashed", "Soft"));
        m.add(new Setting.Tint("color", "Color")); twoTone(m, 0xFF6FB5);
        m.add(slider("thickness", "Thickness", 1.4, 0.4, 4, 0.2)); m.add(slider("opacity", "Opacity", 0.9, 0.2, 1, 0.05));
        Setting.Toggle fill = m.add(new Setting.Toggle("fill", "Filled sides", false));
        m.add(slider("fill_strength", "Fill strength", 0.14, 0.04, 0.35, 0.01)).visibleWhen(() -> fill.value);
        m.add(new Setting.Toggle("pulse", "Pulse", false)); m.add(new Setting.Toggle("glow", "Glow", true));

        m = module("hurt_flash", "Hurt Flash", "A colored flash at the screen edges when you take damage", Category.VISUALS);
        m.add(new Setting.Tint("color", "Color", 0xFF2B3A));
        m.add(new Setting.Choice("style", "Style", "Edges", "Edges", "Full", "Corners"));
        m.add(slider("strength", "Intensity", 0.5, 0.1, 0.9, 0.05)); m.add(slider("duration", "Duration (ms)", 450, 150, 1200, 50));
        Setting.Toggle low = m.add(new Setting.Toggle("low", "Pulse when health is low", false));
        m.add(slider("threshold", "Low health (hearts)", 4, 1, 10, 0.5)).visibleWhen(() -> low.value);

        m = module("cinema_bars", "Cinema Bars", "Black bars above and below the view for a film look", Category.VISUALS);
        m.add(new Setting.Tint("color", "Color", 0x000000));
        m.add(slider("size", "Bar height", 0.09, 0.03, 0.2, 0.01)); m.add(slider("opacity", "Opacity", 1, 0.3, 1, 0.05));

        m = module("speed_lines", "Speed Lines", "Streaks at the screen edges while you move fast", Category.VISUALS);
        m.add(new Setting.Tint("color", "Color", 0xFFFFFF));
        m.add(slider("start", "Starts at (blocks/s)", 7, 4, 20, 0.5)); m.add(slider("amount", "Lines", 22, 8, 48, 1));
        m.add(slider("opacity", "Opacity", 0.5, 0.1, 1, 0.05));
    }

    private void visuals065() {
        Module m = module("sky_halos", "Sun and Moon Halos", "The soft ring of ice-crystal light around the moon and sun", Category.WORLD);
        m.add(new Setting.Tint("color", "Color", 0xDCE8FF));
        m.add(new Setting.Toggle("prismatic", "Rainbow edge", true));
        m.add(new Setting.Toggle("sun", "Also around the sun", true));
        m.add(slider("size", "Size", 1, 0.5, 1.6, 0.05)); m.add(slider("intensity", "Intensity", 0.7, 0.2, 1, 0.05));

        m = module("eclipse", "Eclipse", "The moon slides across the sun, with a glowing corona", Category.WORLD);
        m.add(new Setting.Tint("color", "Corona color", 0xCFE0FF));
        Setting.Toggle auto = m.add(new Setting.Toggle("auto", "Slowly passes over", true));
        m.add(slider("cover", "Coverage", 1, 0.2, 1, 0.02)).visibleWhen(() -> !auto.value);
        m.add(slider("cycle", "Pass takes (seconds)", 90, 30, 300, 10)).visibleWhen(() -> auto.value);
        m.add(slider("size", "Size", 1, 0.7, 1.5, 0.05));

        m = module("comet", "Comet", "A comet with a long glowing tail crossing the night sky", Category.WORLD);
        m.add(new Setting.Tint("color", "Tail color", 0x8FD8FF)); twoTone(m, 0xFFE2A8);
        m.add(slider("size", "Size", 1, 0.5, 2, 0.1)); m.add(slider("tail", "Tail length", 1, 0.4, 2, 0.1));
        m.add(slider("period", "Passes every (seconds)", 150, 40, 600, 10));
        m.add(new Setting.Toggle("always", "Stay in the sky", false));

        m = module("constellations", "Constellations", "Star patterns joined by faint lines", Category.WORLD);
        m.add(new Setting.Tint("color", "Color", 0xBFD4FF));
        m.add(slider("count", "Patterns", 6, 2, 12, 1)); m.add(slider("lines", "Line brightness", 0.5, 0.1, 1, 0.05));
        m.add(slider("brightness", "Star brightness", 0.9, 0.3, 1, 0.05));

        m = module("lightning", "Distant Lightning", "Far-off bolts and flashes in the clouds", Category.WORLD);
        m.add(new Setting.Tint("color", "Color", 0xDCE6FF));
        m.add(slider("frequency", "How often", 1, 0.3, 3, 0.1)); m.add(slider("size", "Size", 1, 0.5, 1.8, 0.1));
        m.add(new Setting.Toggle("rain_only", "Only while it rains", true));

        m = module("butterflies", "Butterflies", "Colorful butterflies fluttering around you by day", Category.VISUALS);
        m.add(slider("amount", "Amount", 8, 2, 24, 1)); m.add(slider("size", "Size", 1, 0.6, 2.2, 0.1));
        m.add(slider("speed", "Flutter speed", 1, 0.4, 2.5, 0.1));
        m.add(new Setting.Toggle("night", "Also at night", false));

        m = module("wind_lines", "Wind Lines", "Thin streaks showing the wind drifting past", Category.VISUALS);
        m.add(new Setting.Tint("color", "Color", 0xFFFFFF));
        m.add(slider("amount", "Amount", 18, 4, 40, 1)); m.add(slider("length", "Length", 2.4, 1, 5, 0.1));
        m.add(slider("speed", "Speed", 1, 0.3, 3, 0.1)); m.add(slider("opacity", "Opacity", 0.55, 0.1, 1, 0.05));
        Setting.Toggle shift = m.add(new Setting.Toggle("shift", "Wind slowly changes direction", true));
        m.add(slider("direction", "Direction", 45, 0, 355, 5)).visibleWhen(() -> !shift.value);

        m = module("breath", "Frosty Breath", "Little clouds of breath in front of you", Category.PLAYER);
        m.add(new Setting.Tint("color", "Color", 0xF2F7FF));
        m.add(slider("interval", "Every (seconds)", 3.4, 2, 7, 0.2)); m.add(slider("size", "Size", 1, 0.5, 2, 0.1));
        m.add(new Setting.Toggle("cold", "Only at night or in the rain", true));

        m = module("lens_flare", "Lens Flare", "Light streaks and soft rings when you look at the sun", Category.VISUALS);
        m.add(new Setting.Tint("color", "Color", 0xFFE3B0));
        m.add(slider("strength", "Intensity", 0.6, 0.1, 1, 0.05)); m.add(slider("size", "Size", 1, 0.5, 1.8, 0.1));
        m.add(new Setting.Toggle("streak", "Horizontal streak", true));
        m.add(new Setting.Toggle("ghosts", "Ghost rings", true));

        m = module("dusk_glow", "Horizon Glow", "A band of sunrise and sunset color around the whole horizon", Category.WORLD);
        Setting.Toggle own = m.add(new Setting.Toggle("own", "Use my own color", false));
        m.add(new Setting.Tint("color", "Color", 0xFF8A3D)).visibleWhen(() -> own.value);
        m.add(slider("intensity", "Intensity", 0.6, 0.1, 1, 0.05)); m.add(slider("height", "Height", 1, 0.5, 2, 0.1));
        m.add(slider("spread", "Spread around you", 0.7, 0.2, 1, 0.05));

        m = module("film_grain", "Film Grain", "A fine moving grain over the whole picture", Category.VISUALS);
        m.add(slider("amount", "Amount", 140, 40, 400, 10)); m.add(slider("size", "Grain size", 1, 0.5, 2.5, 0.1));
        m.add(slider("opacity", "Opacity", 0.18, 0.05, 0.5, 0.01));
        m.add(new Setting.Toggle("tinted", "Warm tint", false));

        m = module("raindrops", "Screen Raindrops", "Drops that run down the screen while it rains", Category.VISUALS);
        m.add(new Setting.Tint("color", "Color", 0xD6E8FF));
        m.add(slider("amount", "Drops", 26, 6, 60, 1)); m.add(slider("size", "Size", 1, 0.6, 2, 0.1));
        m.add(slider("opacity", "Opacity", 0.5, 0.1, 1, 0.05));
        m.add(new Setting.Toggle("rain_only", "Only while it rains", true));
    }

    /** Colour presets shared by the three auroras; Custom shows two colour pickers. */
    private static void auroraColors(Module m, String preset) {
        Setting.Choice choice = m.add(new Setting.Choice("preset", "Preset", preset,
                "Aurora", "White", "Emerald", "Rose", "Dusk", "Nebula", "Custom"));
        m.add(new Setting.Tint("color", "Bottom color", 0x35F2A6)).visibleWhen(() -> choice.is("Custom"));
        m.add(new Setting.Tint("top_color", "Top color", 0x4D6DFF)).visibleWhen(() -> choice.is("Custom"));
    }

    private static Setting.Tint tint() { return new Setting.Tint("color", "Color"); }

    /** A switch for a second colour, and the colour itself once it is on. */
    private static void twoTone(Module m, int second) {
        Setting.Toggle two = m.add(new Setting.Toggle("two_tone", "Two colors", false));
        m.add(new Setting.Tint("color2", "Second color", second)).visibleWhen(() -> two.value);
    }

    public Modules() {
        Module m;
        m = module("hit_effects", "Hit Effects", "Bursts of light on entities you attack", Category.COMBAT);
        m.add(new Setting.Choice("style", "Style", "Burst", "Burst", "Ring", "Spiral", "Stars", "Hearts",
                "Shatter", "Lightning"));
        m.add(tint()); twoTone(m, 0xFFFFFF); m.add(slider("amount", "Amount", 18, 6, 48, 1)); m.add(slider("size", "Size", 0.8, 0.3, 2, 0.1));

        m = module("kill_effect", "Kill Effect", "Celebrates a target you hit being eliminated", Category.COMBAT);
        m.add(new Setting.Choice("style", "Style", "Pillar", "Pillar", "Nova", "Lightning Strike", "Fireworks",
                "Soul", "Vortex"));
        m.add(tint()); twoTone(m, 0x27C8E8); m.add(slider("size", "Size", 1.2, 0.5, 2.5, 0.1));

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
        m.add(new Setting.Choice("style", "Style", "Cross", "Cross", "Plus", "Ring", "Corners", "Burst"));
        m.add(tint()); m.add(slider("size", "Size", 7, 4, 16, 1)); m.add(slider("duration", "Duration (ms)", 220, 80, 600, 20));
        m.add(slider("thickness", "Thickness", 1.2, 0.6, 3, 0.2)); m.add(new Setting.Toggle("pop", "Pop outwards", false));

        m = module("jump_circles", "Jump Circles", "Circles on the ground when you jump or land", Category.MOVEMENT);
        m.add(new Setting.Choice("style", "Style", "Ring", "Ring", "Double", "Ripple", "Arcs", "Hexagon", "Star",
                "Rune", "Shockwave"));
        m.add(tint()); twoTone(m, 0xFF6FB5); m.add(slider("size", "Size", 1.2, 0.5, 3, 0.1)); m.add(slider("speed", "Animation speed", 1, 0.4, 2.5, 0.1));
        m.add(new Setting.Toggle("jump", "On jump", true)); m.add(new Setting.Toggle("land", "On landing", true));

        m = module("motion_trail", "Motion Trail", "A smooth ribbon of light behind your character", Category.MOVEMENT);
        m.add(new Setting.Choice("style", "Style", "Ribbon", "Ribbon", "Lines", "Helix", "Sparkles", "Stars"));
        m.add(tint()); twoTone(m, 0xFF6FB5); m.add(slider("size", "Size", 0.7, 0.3, 2, 0.1));
        m.add(slider("length", "Length", 1, 0.5, 3, 0.1));

        m = module("fps_boost", "FPS Boost (Potato Mode)", "Lowers video settings; restores them when off", Category.VISUALS);
        m.add(slider("distance", "Render distance (max)", 6, 2, 12, 1));
        m.add(new Setting.Toggle("uncap", "VSync off, no FPS limit", true));
        m.add(new Setting.Toggle("details", "Less world detail", true));
        Setting.Toggle distant = m.add(new Setting.Toggle("distant", "Smaller simulation and weather range", true));
        m.add(slider("simulation", "Simulation distance (max)", 5, 5, 12, 1)).visibleWhen(() -> distant.value);
        m.add(new Setting.Toggle("particles", "Minimal particles", true));
        m.add(new Setting.Toggle("graphics", "Fast graphics", true));
        m.add(new Setting.Toggle("lighting", "Smooth lighting off", true));
        m.add(new Setting.Toggle("shadows", "Entity shadows off", true));
        m.add(new Setting.Toggle("clouds", "Clouds off", true));
        m.add(new Setting.Toggle("effects", "Pause NEXORA effects", true));

        m = module("adaptive_fps", "Adaptive FPS", "Lowers render distance when FPS drops and raises it back when there is room", Category.VISUALS);
        m.add(slider("target", "Target FPS", 60, 30, 240, 5)); m.add(slider("min", "Lowest render distance", 6, 2, 16, 1));
        m.add(slider("tolerance", "Wait until this far below (%)", 15, 5, 30, 1));
        m.add(new Setting.Toggle("relief", "Pause NEXORA effects while below target", true));

        m = module("drift", "Drift", "Wireframe shapes and motes floating in the world", Category.VISUALS);
        m.add(new Setting.Choice("shape", "Shape", "Mixed", "Mixed", "Cubes", "Diamonds", "Motes", "Stars", "Hearts",
                "Crystals"));
        m.add(tint()); m.add(slider("amount", "Amount", 9, 1, 24, 1)); m.add(slider("radius", "Radius", 7, 3, 14, 1));
        m.add(slider("speed", "Animation speed", 1, 0, 3, 0.1));

        hitboxes();
        visuals064();
        visuals065();

        m = module("bloom", "Bloom", "Soft glow around the HUD, dimmed in the dark", Category.VISUALS);
        m.add(tint()); m.add(slider("intensity", "Intensity", 0.4, 0.1, 1, 0.05)); m.add(new Setting.Toggle("hud", "HUD halo", true));
        m.add(slider("reach", "Glow reach", 1, 0.5, 2.5, 0.1));
        m.add(slider("night", "Night strength", 0.25, 0, 1, 0.05)); m.add(new Setting.Toggle("edge", "Screen edge glow", false));

        m = module("fireflies", "Fireflies", "Blinking lights wandering around you", Category.VISUALS);
        m.add(new Setting.Tint("color", "Color", 0xD8FF6A));
        m.add(slider("amount", "Amount", 34, 6, 70, 1)); m.add(slider("radius", "Radius", 9, 4, 16, 1));
        m.add(slider("size", "Size", 1, 0.5, 2.5, 0.1)); m.add(slider("speed", "Animation speed", 1, 0.2, 3, 0.1));

        m = module("petals", "Falling Petals", "Petals, leaves or rising embers around you", Category.VISUALS);
        m.add(new Setting.Choice("style", "Style", "Petals", "Petals", "Leaves", "Embers"));
        m.add(new Setting.Toggle("natural", "Natural colors", true));
        Setting.Toggle natural = (Setting.Toggle) m.setting("natural");
        m.add(tint()).visibleWhen(() -> !natural.value);
        m.add(slider("amount", "Amount", 150, 20, 300, 10)); m.add(slider("speed", "Animation speed", 1, 0.3, 3, 0.1));

        m = module("vignette", "Vignette", "Soft color shading around the screen edges", Category.VISUALS);
        m.add(new Setting.Tint("color", "Color", 0x000000));
        m.add(slider("strength", "Intensity", 0.4, 0.1, 0.8, 0.05)); m.add(slider("size", "Size", 0.22, 0.1, 0.4, 0.01));

        // Kept faint on purpose: it is a mood, not a way to change what can be seen.
        m = module("color_wash", "Color Wash", "A faint color tint over the screen", Category.VISUALS);
        m.add(new Setting.Tint("color", "Color", 0xFF9447)); m.add(slider("strength", "Intensity", 0.06, 0.02, 0.15, 0.01));
        Setting.Toggle fade = m.add(new Setting.Toggle("gradient", "Gradient (top to bottom)", false));
        m.add(new Setting.Tint("color2", "Bottom color", 0x4A7BFF)).visibleWhen(() -> fade.value);

        m = module("glow", "Glow", "Cosmetic aura around your own character", Category.PLAYER);
        m.add(new Setting.Choice("style", "Style", "Orbs", "Orbs", "Rings", "Helix", "Halo", "Flames", "Hearts",
                "Galaxy"));
        m.add(tint()); twoTone(m, 0x27C8E8); m.add(slider("density", "Density", 3, 1, 10, 1)); m.add(slider("radius", "Radius", 0.7, 0.4, 1.5, 0.1));

        m = module("wings", "Wings", "Wings on your back or elytra, seen in third person", Category.PLAYER);
        m.add(new Setting.Choice("style", "Style", "Angel", "Angel", "Dragon", "Fairy", "Butterfly", "Demon",
                "Phoenix", "Crystal", "Energy", "Mecha", "Bone"));
        m.add(new Setting.Tint("color", "Color", 0xFFFFFF)); m.add(new Setting.Tint("color2", "Tip color", 0xA9C9FF));
        m.add(slider("size", "Size", 1, 0.6, 1.6, 0.05)); m.add(slider("speed", "Beat speed", 1, 0, 3, 0.1));
        m.add(slider("spread", "Spread", 0.5, 0, 1, 0.05)); m.add(slider("lift", "Position on back", 0, -0.3, 0.3, 0.05));
        m.add(new Setting.Toggle("glow", "Glow", true));
        m.add(new Setting.Toggle("elytra", "Replace elytra with wings", true));

        m = module("blade", "Blade Cosmetics", "Swing trail while holding a sword", Category.PLAYER);
        m.add(new Setting.Choice("style", "Style", "Arc", "Arc", "Sparks", "Twin", "Flame", "Lightning")); m.add(tint());
        twoTone(m, 0xFFFFFF);
        m.add(slider("size", "Size", 0.7, 0.3, 1.5, 0.1));

        m = module("sky", "Aurora Sky", "Aurora curtains up in the sky", Category.WORLD);
        m.add(new Setting.Choice("version", "Version", "Classic", "Classic", "Remastered"));
        auroraColors(m, "Aurora");
        m.add(slider("intensity", "Intensity", 0.6, 0.1, 1, 0.05)); m.add(slider("speed", "Animation speed", 1, 0, 3, 0.1));
        m.add(slider("lift", "Height", 0, -10, 25, 1));

        m = module("aurora_pillars", "Aurora Pillars", "Shafts of light rising around the horizon", Category.WORLD);
        auroraColors(m, "White");
        m.add(slider("intensity", "Intensity", 0.7, 0.1, 1, 0.05)); m.add(slider("speed", "Animation speed", 1, 0, 3, 0.1));
        m.add(slider("amount", "Amount", 26, 8, 48, 1));

        m = module("aurora_corona", "Aurora Corona", "Rays spreading from a point overhead", Category.WORLD);
        auroraColors(m, "Emerald");
        m.add(slider("intensity", "Intensity", 0.65, 0.1, 1, 0.05)); m.add(slider("speed", "Animation speed", 1, 0, 3, 0.1));
        m.add(slider("reach", "Size", 34, 15, 55, 1));

        m = module("fog", "Custom Fog", "Recolors the game's own fog and brings it closer", Category.WORLD);
        m.add(new Setting.Tint("color", "Color", 0xC9D2DE));
        m.add(slider("distance", "Distance (blocks)", 64, 12, 192, 4));
        m.add(slider("softness", "Softness", 0.8, 0.1, 1, 0.05));
        m.add(slider("strength", "Color strength", 1, 0, 1, 0.05));
        Setting.Toggle night = m.add(new Setting.Toggle("night_color", "Own night color", false));
        m.add(new Setting.Tint("night", "Night color", 0x0B1026)).visibleWhen(() -> night.value);
        m.add(new Setting.Toggle("dim", "Darker at night", true)).visibleWhen(() -> !night.value);
        Setting.Toggle dusk = m.add(new Setting.Toggle("dusk", "Tint at sunrise and sunset", false));
        m.add(new Setting.Tint("dusk_color", "Sunrise / sunset color", 0xFF9A5C)).visibleWhen(() -> dusk.value);
        Setting.Toggle valley = m.add(new Setting.Toggle("valley", "Valley fog (thicker down low)", false));
        m.add(slider("level", "Valley height (Y)", 64, -32, 200, 4)).visibleWhen(() -> valley.value);
        m.add(slider("valley_thickness", "Valley thickness", 0.5, 0.35, 0.95, 0.05)).visibleWhen(() -> valley.value);
        Setting.Toggle rain = m.add(new Setting.Toggle("rain", "Thicker and greyer in rain", false));
        m.add(slider("rain_amount", "Rain thickness", 0.4, 0.1, 0.6, 0.05)).visibleWhen(() -> rain.value);
        m.add(slider("breathing", "Breathing", 0, 0, 0.4, 0.05));

        m = module("starfield", "Extra Stars", "Hundreds of twinkling stars", Category.WORLD);
        m.add(new Setting.Tint("color", "Color", 0xFFFFFF));
        m.add(slider("amount", "Amount", 450, 50, 900, 25)); m.add(slider("size", "Size", 1, 0.5, 2.5, 0.1));
        m.add(slider("twinkle", "Twinkle", 0.7, 0, 1, 0.05)); m.add(new Setting.Toggle("mixed", "Colored stars", false));
        m.add(new Setting.Toggle("night", "Only at night", true));

        m = module("shooting_stars", "Shooting Stars", "Meteors streaking across the sky", Category.WORLD);
        m.add(new Setting.Tint("color", "Color", 0xDDE6FF)); m.add(slider("frequency", "How often", 1.5, 0.3, 5, 0.1));
        m.add(slider("size", "Size", 1, 0.5, 3, 0.1)); m.add(slider("length", "Tail length", 1, 0.4, 3, 0.1));

        m = module("weather", "Weather", "Minecraft's own rain or snow, only for you", Category.WORLD);
        m.add(new Setting.Choice("type", "Type", "Snow", "Rain", "Snow"));
        m.add(slider("intensity", "Intensity", 0.8, 0.2, 1, 0.05)); m.add(slider("radius", "Radius", 8, 4, 10, 1));

        m = module("no_clouds", "Turn Off Clouds", "Hides Minecraft's clouds", Category.WORLD);

        m = module("sun_rays", "Sun Rays", "Light beams fanning out from the sun", Category.WORLD);
        m.add(new Setting.Tint("ray_color", "Color", 0xFFDF9E)); m.add(slider("intensity", "Intensity", 0.5, 0.1, 1, 0.05));
        m.add(slider("count", "Beams", 11, 5, 24, 1)); m.add(slider("reach", "Beam length", 1, 0.5, 2, 0.1));
        m.add(slider("spin", "Animation speed", 1, 0, 5, 0.1));

        m = module("mist", "Mist", "Patchy mist and haze drifting along the ground", Category.WORLD);
        m.add(new Setting.Tint("haze_color", "Color", 0xD3DBE6)); m.add(slider("intensity", "Intensity", 0.55, 0.1, 1, 0.05));
        m.add(slider("blocks", "Height (blocks)", 2.5, 1, 6, 0.5)); m.add(slider("radius", "Radius", 20, 10, 30, 1));
        m.add(slider("speed", "Drift speed", 1, 0, 3, 0.1));

        m = module("crosshair", "Crosshair", "Replaces the vanilla crosshair with your own", Category.CROSSHAIR);
        m.add(new Setting.Choice("style", "Style", "Gap", Crosshairs.names()));
        for (int i = 1; i <= Crosshairs.CUSTOM_SLOTS; i++)
            m.add(new Setting.Pixels("custom" + i, "Custom " + i, Crosshairs.SIZE));
        m.add(new Setting.Tint("color", "Color", 0xFFFFFF));
        m.add(slider("scale", "Pixel size", 2, 1, 6, 1)); m.add(slider("opacity", "Opacity", 1, 0.2, 1, 0.05));
        m.add(new Setting.Toggle("outline", "Dark outline", true));
        m.add(new Setting.Toggle("indicator", "Attack cooldown bar", true));

        HudElement hud = element("fps", "FPS", "Frames per second", true, 0.01f, 0.02f);
        hud.add(new Setting.Toggle("graph", "Live graph", false));
        hud.add(new Setting.Toggle("colors", "Color by speed", false));
        hud = element("ping", "Ping", "Connection latency", true, 0.01f, 0.09f);
        hud.add(new Setting.Toggle("bars", "Signal bars", false));
        hud.add(new Setting.Toggle("colors", "Color by quality", false));
        element("cps", "CPS", "Left and right clicks per second", true, 0.01f, 0.16f)
                .add(new Setting.Toggle("peak", "Best this session", false));
        hud = element("coords", "Coordinates", "Your X, Y and Z position", true, 0.01f, 0.23f);
        hud.add(new Setting.Choice("layout", "Layout", "Stacked", "Stacked", "One line"));
        hud.add(new Setting.Toggle("decimals", "Decimals", false));
        hud.add(new Setting.Toggle("facing", "Facing", false));
        hud = element("clock", "Clock", "The time on your computer", false, 0.82f, 0.02f);
        hud.add(new Setting.Choice("format", "Format", "24-hour", "24-hour", "12-hour"));
        hud.add(new Setting.Toggle("seconds", "Seconds", false));
        element("compass", "Compass", "A sliding strip showing which way you face", false, 0.5f, 0.16f)
                .add(slider("width", "Width", 150, 90, 240, 10));
        element("speed", "Speed", "How fast you are moving, in blocks per second", false, 0.01f, 0.31f)
                .add(new Setting.Choice("unit", "Unit", "blocks/s", "blocks/s", "km/h"));
        hud = element("armor", "Armor Wear", "How much wear is left on each armor piece", false, 0.01f, 0.38f);
        hud.add(new Setting.Toggle("percent", "Show percentages", false));
        hud.add(new Setting.Toggle("colors", "Color by wear", true));
        hud = element("combo", "Combo", "Your hits in a row", false, 0.5f, 0.3f);
        hud.add(slider("timeout", "Reset after (seconds)", 2.5, 1, 5, 0.5));
        hud.add(new Setting.Toggle("pulse", "Pulse on each hit", true));
        hud = element("gametime", "Game Time", "The time and day in the world", false, 0.82f, 0.09f);
        hud.add(new Setting.Choice("format", "Format", "24-hour", "24-hour", "12-hour"));
        hud.add(new Setting.Toggle("day", "Day number", true));
        HudElement k = element("keystrokes", "Keystrokes", "Animated movement keys and mouse buttons", true, 0.01f, 0.75f);
        k.add(new Setting.Toggle("space", "Space bar", true));
        k.add(new Setting.Toggle("sprint", "Sprint indicator", false));
        k.add(new Setting.Toggle("sneak", "Sneak indicator", false));
        k.add(new Setting.Toggle("clicks", "CPS on mouse buttons", true));
        k.add(new Setting.Toggle("glow", "Glow when pressed", false));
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
