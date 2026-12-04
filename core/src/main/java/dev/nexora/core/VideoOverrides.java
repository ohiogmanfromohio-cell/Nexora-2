package dev.nexora.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.nexora.core.VideoOptions.Option;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Applies FPS Boost and Turn Off Clouds to the game's video settings. The player's own values are
 * written to disk before anything is changed, so they come back even after a crash.
 */
public final class VideoOverrides {
    /** Ticks the request must stay unchanged, so dragging a slider does not reload the world repeatedly. */
    static final int SETTLE_TICKS = 6;

    private final Nexora nx;
    private final VideoOptions video;
    private final Path backup;
    private final Consumer<String> log;
    private final Map<Option, Integer> originals = new EnumMap<>(Option.class);
    private final Map<Option, Integer> written = new EnumMap<>(Option.class);
    // Adaptive FPS: the render distance it currently asks for, and a running average of the frame rate.
    private int level = -1, sampleCount, cooldown = ADAPT_WARMUP;
    private long sampleSum;
    private static final int ADAPT_WINDOW = 100, ADAPT_WARMUP = 200, ADAPT_COOLDOWN = 200;
    private String lastRequest = "";
    private int stable;

    public VideoOverrides(Nexora nx, VideoOptions video, Path configDir, Consumer<String> log) {
        this.nx = nx; this.video = video; this.log = log;
        backup = configDir.resolve("video-backup.json");
        load();
        nx.modules.get("fps_boost").setting("shadows").visibleWhen(() -> video.supports(Option.ENTITY_SHADOWS));
    }

    private Map<Option, Integer> request() {
        Map<Option, Integer> want = new EnumMap<>(Option.class);
        Module boost = nx.modules.get("fps_boost");
        if (boost.enabled) {
            want.put(Option.RENDER_DISTANCE, (int) boost.num("distance"));
            if (boost.on("particles")) want.put(Option.PARTICLES, 0);
            if (boost.on("graphics")) want.put(Option.GRAPHICS, 0);
            if (boost.on("lighting")) want.put(Option.SMOOTH_LIGHTING, 0);
            if (boost.on("shadows")) want.put(Option.ENTITY_SHADOWS, 0);
            if (boost.on("clouds")) want.put(Option.CLOUDS, 0);
            if (boost.on("uncap")) {
                want.put(Option.VSYNC, 0);
                want.put(Option.FRAME_LIMIT, 0);
            }
            if (boost.on("distant")) {
                want.put(Option.SIMULATION_DISTANCE, (int) boost.num("simulation"));
                want.put(Option.WEATHER_RADIUS, 3);
            }
            if (boost.on("details")) {
                want.put(Option.ENTITY_DISTANCE, 0);
                want.put(Option.BIOME_BLEND, 0);
                want.put(Option.TRANSPARENCY, 0);
            }
        }
        Integer dynamic = adaptive();
        if (dynamic != null) {
            Integer boosted = want.get(Option.RENDER_DISTANCE);
            want.put(Option.RENDER_DISTANCE, boosted == null ? dynamic : Math.min(boosted, dynamic));
        }
        if (nx.modules.get("no_clouds").enabled) want.put(Option.CLOUDS, 0);
        for (Option o : Option.values()) if (!video.supports(o)) want.remove(o);
        return want;
    }

    /**
     * Adaptive FPS: watches the frame rate and moves the render distance between the player's own value
     * (the ceiling, never exceeded) and a floor. Returns the distance to ask for, or null when switched off.
     */
    private Integer adaptive() {
        Module a = nx.modules.get("adaptive_fps");
        if (!a.enabled || !video.supports(Option.RENDER_DISTANCE)) {
            level = -1; sampleCount = 0; sampleSum = 0; cooldown = ADAPT_WARMUP;
            nx.fpsRelief = false;
            return null;
        }
        Integer own = originals.get(Option.RENDER_DISTANCE);
        int ceiling = own != null ? own : video.read(Option.RENDER_DISTANCE);
        int floor = Math.min(ceiling, (int) a.num("min"));
        if (level < 0 || level > ceiling) level = ceiling;
        sampleSum += nx.platform.fps(); sampleCount++;
        if (cooldown > 0) cooldown--;
        if (sampleCount >= ADAPT_WINDOW) {
            double average = sampleSum / (double) sampleCount;
            sampleSum = 0; sampleCount = 0;
            double target = a.num("target");
            // A frame cap below the target is what the game can reach at most.
            if (video.supports(Option.FRAME_LIMIT) && !originals.containsKey(Option.FRAME_LIMIT)) {
                int cap = video.read(Option.FRAME_LIMIT);
                if (cap > 0 && cap < video.lowest(Option.FRAME_LIMIT)) target = Math.min(target, cap);
            }
            double low = target * (1 - a.num("tolerance") / 100.0);
            if (average > 0 && average < low) {
                if (cooldown == 0 && level > floor) {
                    // About one chunk for every 7 percent short of the target, at most four at once.
                    int drop = Math.max(1, Math.min(4, (int) Math.round((target - average) / target * 100 / 7)));
                    level = Math.max(floor, level - drop);
                    cooldown = ADAPT_COOLDOWN;
                }
                nx.fpsRelief = a.on("relief") && level <= floor;
            } else if (average >= target * 0.97) {
                nx.fpsRelief = false;
                if (cooldown == 0 && level < ceiling) { level++; cooldown = ADAPT_COOLDOWN; }
            }
        }
        return level;
    }

    /** Call once per game tick. */
    public void tick() {
        Map<Option, Integer> want = request();
        String signature = want.toString();
        if (!signature.equals(lastRequest)) { lastRequest = signature; stable = 0; return; }
        if (stable < SETTLE_TICKS) { stable++; return; }

        EnumSet<Option> fresh = EnumSet.noneOf(Option.class);
        for (Option o : want.keySet()) if (!originals.containsKey(o)) { originals.put(o, video.read(o)); fresh.add(o); }
        if (!fresh.isEmpty() && !save()) {
            // Without a backup nothing is changed.
            for (Option o : fresh) originals.remove(o);
            return;
        }
        EnumSet<Option> changed = EnumSet.noneOf(Option.class);
        boolean restored = false;
        for (Option o : Option.values()) {
            Integer original = originals.get(o);
            if (original == null) continue;
            int now = video.read(o);
            if (want.containsKey(o)) {
                boolean distance = o == Option.RENDER_DISTANCE || o == Option.SIMULATION_DISTANCE || o == Option.WEATHER_RADIUS;
                // Render distance is only ever capped: never above the player's own value.
                int target = distance ? Math.min(original, want.get(o)) : video.lowest(o);
                Integer mine = written.get(o);
                boolean playerLowered = distance && now < target && mine != null && now != mine;
                if (now != target && !playerLowered) { video.write(o, target); changed.add(o); }
                written.put(o, target);
            } else {
                if (now != original) { video.write(o, original); changed.add(o); }
                originals.remove(o);
                written.remove(o);
                restored = true;
            }
        }
        if (restored) save();
        int differing = 0;
        for (Map.Entry<Option, Integer> e : originals.entrySet()) if (video.read(e.getKey()) != e.getValue()) differing++;
        nx.videoChanges = differing;
        if (!changed.isEmpty()) video.applied(changed);
    }

    private boolean save() {
        try {
            if (originals.isEmpty()) { Files.deleteIfExists(backup); return true; }
            JsonObject o = new JsonObject();
            for (Map.Entry<Option, Integer> e : originals.entrySet()) o.add(e.getKey().name(), new JsonPrimitive(e.getValue()));
            Files.createDirectories(backup.getParent());
            Files.write(backup, o.toString().getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException e) {
            log.accept("Could not back up video settings: " + e.getMessage());
            return false;
        }
    }

    private void load() {
        if (!Files.isRegularFile(backup)) return;
        try {
            JsonObject o = new JsonParser().parse(new String(Files.readAllBytes(backup), StandardCharsets.UTF_8)).getAsJsonObject();
            for (Option option : Option.values()) {
                JsonElement e = o.get(option.name());
                if (e != null) originals.put(option, e.getAsInt());
            }
        } catch (IOException | RuntimeException e) {
            log.accept("Unreadable video backup; check your video settings");
        }
    }
}
