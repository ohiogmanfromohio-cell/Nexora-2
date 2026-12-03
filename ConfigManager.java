package dev.nexora.core;

import com.google.gson.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * JSON persistence. nexora.json holds the active profile, friends and play stats;
 * profiles/&lt;name&gt;.json holds modules and preferences. Writes are atomic and off-thread.
 */
public final class ConfigManager {
    public static final int VERSION = 2;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final long DEBOUNCE_MS = 800;

    private final Path root, profileDir;
    private final Modules modules;
    private final Preferences prefs;
    public final List<String> friends = new ArrayList<>();
    public final PlayStats stats = new PlayStats();
    private String profile = "default";
    private long dirtySince = -1;
    private final Consumer<String> log;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "nexora-config");
        t.setDaemon(true);
        return t;
    });

    /** The full path of the folder NEXORA saves into. */
    public String folderPath() { return root.toAbsolutePath().normalize().toString(); }

    /** Replaced by tests so no real file manager is started. Gets the folder, which already exists. */
    public Consumer<Path> opener = ConfigManager::openInFileManager;

    /**
     * Opens the config folder in the computer's file manager, creating it first if the game has not yet
     * saved anything. Runs off the game thread; the result (empty on success) goes to the callback.
     */
    public void openFolder(Consumer<String> done) {
        final Path folder = root.toAbsolutePath().normalize();
        Thread t = new Thread(() -> {
            String problem = "";
            try {
                Files.createDirectories(folder);
                opener.accept(folder);
            } catch (Exception e) {
                problem = "Could not open the folder: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                log.accept(problem);
            }
            done.accept(problem);
        }, "NEXORA open folder");
        t.setDaemon(true);
        t.start();
    }

    private static void openInFileManager(Path folder) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String[] command = os.contains("win") ? new String[]{"explorer.exe", folder.toString()}
                : os.contains("mac") ? new String[]{"open", folder.toString()}
                : new String[]{"xdg-open", folder.toString()};
        try {
            new ProcessBuilder(command).redirectErrorStream(true).start();
        } catch (IOException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    public ConfigManager(Path root, Modules modules, Preferences prefs, Consumer<String> log) {
        this.root = root; this.profileDir = root.resolve("profiles");
        this.modules = modules; this.prefs = prefs; this.log = log;
    }

    public String profile() { return profile; }

    public static boolean validName(String n) { return n != null && n.matches("[A-Za-z0-9_-]{1,24}"); }

    public List<String> profiles() {
        TreeSet<String> names = new TreeSet<>();
        names.add(profile);
        try (java.util.stream.Stream<Path> files = Files.list(profileDir)) {
            files.map(p -> p.getFileName().toString()).filter(f -> f.endsWith(".json"))
                    .map(f -> f.substring(0, f.length() - 5)).filter(ConfigManager::validName).forEach(names::add);
        } catch (IOException ignored) { /* directory not created yet */ }
        return new ArrayList<>(names);
    }

    public void loadAll() {
        JsonObject g = read(root.resolve("nexora.json"));
        if (g != null) {
            JsonElement p = g.get("profile");
            if (p != null && p.isJsonPrimitive() && validName(p.getAsString())) profile = p.getAsString();
            if (g.get("friends") != null && g.get("friends").isJsonArray()) {
                friends.clear();
                for (JsonElement e : g.get("friends").getAsJsonArray()) if (e.isJsonPrimitive()) addFriend(e.getAsString());
            }
            JsonObject s = object(g, "stats");
            if (s != null) stats.load(s);
        }
        loadProfile();
        dirtySince = -1;
    }

    private void loadProfile() {
        modules.all().forEach(Module::reset);
        prefs.all.forEach(Setting::reset);
        JsonObject o = read(profileDir.resolve(profile + ".json"));
        if (o == null) return;
        JsonObject p = object(o, "preferences");
        if (p != null) for (Setting s : prefs.all) {
            try { s.load(p.get(s.id)); } catch (RuntimeException e) { log.accept("Ignoring preference " + s.id); }
        }
        JsonObject all = object(o, "modules");
        if (all == null) return;
        for (Module m : modules.all()) {
            JsonObject mo = object(all, m.id);
            if (mo != null) {
                try { m.load(mo); } catch (RuntimeException e) { m.reset(); log.accept("Reset invalid module " + m.id); }
            }
        }
        moveCoinShower(all);
    }

    /** Up to 0.4, Coin Shower was a Kill Effect style. Profiles that used it keep their coins. */
    private void moveCoinShower(JsonObject all) {
        JsonObject kill = object(all, "kill_effect");
        if (kill == null || object(all, "coin_shower") != null) return;
        JsonElement style = kill.get("style");
        if (style == null || !style.isJsonPrimitive() || !style.getAsString().equals("Coin Shower")) return;
        Module from = modules.get("kill_effect"), to = modules.get("coin_shower");
        to.enabled = from.enabled;
        to.setting("size").load(kill.get("size"));
        from.enabled = false;
    }

    private static JsonObject object(JsonObject parent, String key) {
        JsonElement e = parent.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private JsonObject read(Path file) {
        if (!Files.isRegularFile(file)) return null;
        try {
            return new JsonParser().parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            Path backup = file.resolveSibling(file.getFileName() + ".broken");
            log.accept("Unreadable config " + file.getFileName() + ", using defaults; copy kept as " + backup.getFileName());
            try { Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING); } catch (IOException ignored) { }
            return null;
        }
    }

    private String globalJson() {
        JsonObject g = new JsonObject();
        g.addProperty("version", VERSION);
        g.addProperty("profile", profile);
        JsonArray a = new JsonArray();
        for (String friend : friends) a.add(new JsonPrimitive(friend));
        g.add("friends", a);
        g.add("stats", stats.save());
        return GSON.toJson(g);
    }

    private String profileJson() {
        JsonObject o = new JsonObject();
        o.addProperty("version", VERSION);
        JsonObject p = new JsonObject();
        for (Setting s : prefs.all) p.add(s.id, s.save());
        o.add("preferences", p);
        JsonObject ms = new JsonObject();
        for (Module m : modules.all()) ms.add(m.id, m.save());
        o.add("modules", ms);
        return GSON.toJson(o);
    }

    private void write(Path file, String text) {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(tmp, text.getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            log.accept("Could not save " + file.getFileName() + ": " + e.getMessage());
        }
    }

    /** Snapshots on the calling thread, writes in the background. */
    public Future<?> save() {
        dirtySince = -1;
        String g = globalJson(), p = profileJson();
        Path pf = profileDir.resolve(profile + ".json");
        return writer.submit(() -> { write(pf, p); write(root.resolve("nexora.json"), g); });
    }

    public void flush() {
        try { save().get(3, TimeUnit.SECONDS); }
        catch (Exception e) { log.accept("Config flush failed: " + e); }
    }

    public void markDirty(long nowMs) { dirtySince = nowMs; }
    public void autosave(long nowMs) { if (dirtySince >= 0 && nowMs - dirtySince >= DEBOUNCE_MS) save(); }

    private void await() {
        try { writer.submit(() -> { }).get(3, TimeUnit.SECONDS); } catch (Exception ignored) { }
    }

    public void switchTo(String name) {
        if (!validName(name) || name.equals(profile)) return;
        flush();
        profile = name;
        loadProfile();
        flush();
    }

    /** Creates a profile as a copy of the current settings and switches to it. */
    public boolean create(String name) {
        if (!validName(name) || profiles().stream().anyMatch(name::equalsIgnoreCase)) return false;
        flush();
        profile = name;
        flush();
        return true;
    }

    public boolean delete(String name) {
        if (!validName(name) || name.equals(profile)) return false;
        await();
        try { return Files.deleteIfExists(profileDir.resolve(name + ".json")); }
        catch (IOException e) { return false; }
    }

    /** Discards unsaved in-memory changes and re-reads the active profile. */
    public void reload() { await(); dirtySince = -1; loadProfile(); }

    public void resetSettings() {
        modules.all().forEach(Module::reset);
        prefs.all.forEach(Setting::reset);
        save();
    }

    public boolean addFriend(String n) {
        if (n == null || !n.matches("[A-Za-z0-9_]{1,16}") || friends.stream().anyMatch(n::equalsIgnoreCase)) return false;
        friends.add(n);
        return true;
    }
}
