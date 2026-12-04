package dev.nexora.core;

import java.nio.file.Path;
import java.util.function.Consumer;

/** Shared client state. One instance per game. */
public final class Nexora {
    public final Modules modules = new Modules();
    public final Preferences prefs = new Preferences();
    public final ConfigManager config;
    public final Platform platform;
    public final ClickCounter leftClicks = new ClickCounter(), rightClicks = new ClickCounter();
    public final Lang lang;
    /** Bitcoin Larp's made-up market, wallet and mining. */
    public final dev.nexora.core.larp.Larp larp;
    /** How many video settings currently differ from the player's own, for FPS Boost's status line. */
    public int videoChanges;
    /** Set once the game has run NEXORA's fog hook, so the menu can say if Custom Fog cannot work. */
    public boolean fogHooked;
    /** Your hits in a row: counts up while each lands within a few seconds of the last. */
    public int combo;
    public long comboAt = -100000;
    /** True while wings were drawn on the player last frame; the elytra only steps aside then. */
    public boolean wingsDrawn;
    /** Custom Fog's rules, applied by each version's fog hook. */
    public final dev.nexora.core.fx.FogControl fog;
    /** Replaced by tests. Nothing runs until the Spotify HUD asks it for a reading. */
    public dev.nexora.core.media.MediaSource media;

    public Nexora(Platform platform, Path configDir, Consumer<String> log) {
        this.platform = platform;
        config = new ConfigManager(configDir, modules, prefs, log);
        lang = new Lang(prefs);
        larp = new dev.nexora.core.larp.Larp(this);
        fog = new dev.nexora.core.fx.FogControl(this);
        media = new dev.nexora.core.media.SystemMediaSource(log);
        config.loadAll();
        // Settings that only make sense on some game versions are hidden elsewhere.
        modules.get("crosshair").setting("indicator").visibleWhen(platform::hasAttackCooldown);
        // So did the elytra.
        modules.get("wings").setting("elytra").visibleWhen(platform::hasAttackCooldown);
        // Sweep attacks and damage hearts arrived with the same 1.9 combat update.
        for (String id : new String[]{"sweep", "sweepColor", "hearts"})
            modules.get("sword_fx").setting(id).visibleWhen(platform::hasAttackCooldown);
    }

    /**
     * Whether your own elytra model should be left out because wings are drawn in its place. When the
     * wings cannot be drawn, the elytra stays, so your back is never left empty.
     */
    public boolean wingsReplaceElytra() {
        Module wings = modules.get("wings");
        return wingsDrawn && wings.enabled && wings.on("elytra") && !effectsPaused();
    }

    /** Set by Adaptive FPS while the frame rate stays under target even at the lowest render distance. */
    public volatile boolean fpsRelief;

    private float light = -1;
    private long lightAt;

    /** True while FPS Boost asks NEXORA's own effects to stop. */
    public boolean effectsPaused() {
        Module boost = modules.get("fps_boost");
        return fpsRelief || (boost.enabled && boost.on("effects"));
    }

    /**
     * How strong the bloom should be right now: 1 in bright surroundings, falling to the
     * "night strength" setting in the dark. Eased so it never jumps.
     */
    public float glowScale(long nowMs) {
        float target = platform.ambient();
        long elapsed = nowMs - lightAt;
        if (light < 0 || elapsed < 0 || elapsed > 2000) light = target;
        else light += (target - light) * (1 - (float) Math.exp(-elapsed / 300.0));
        lightAt = nowMs;
        float night = (float) modules.get("bloom").num("night");
        return night + (1 - night) * Math.max(0, Math.min(1, (light - 0.2f) / 0.8f));
    }

    public void changed() { config.markDirty(System.currentTimeMillis()); }

    /** Module keybinds. Returns true if any module was toggled. */
    public boolean toggleByKey(int key) {
        boolean hit = false;
        for (Module m : modules.all()) if (key >= 0 && m.bind.key == key) { m.enabled = !m.enabled; hit = true; }
        if (hit) changed();
        return hit;
    }
}
