package dev.nexora;

import dev.nexora.core.*;
import dev.nexora.core.Module;
import dev.nexora.core.fx.*;
import dev.nexora.core.gui.*;
import dev.nexora.core.hud.*;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

/** Headless tests. UI tests click what was actually drawn. */
public final class CoreTest {
    static int passed, failed;
    static void check(String name, boolean ok) {
        if (ok) passed++; else { failed++; System.out.println("FAIL " + name); }
    }

    /** Records draw calls; text is measured as 0.55 em per character. */
    static class Rec extends Canvas {
        record T(String s, float x, float y) { }
        final List<T> texts = new ArrayList<>();
        int rects, clips;
        public void rect(float x, float y, float w, float h, int c) { rects++; }
        public void text(String s, float x, float y, float size, int c) { texts.add(new T(s, x, y)); }
        public float textWidth(String s, float size) { return s.length() * size * 0.55f; }
        public void pushClip(float x, float y, float w, float h) { clips++; }
        public void popClip() { clips--; }
        public boolean head(String n, float x, float y, float s) { return false; }
        public void skin(float x, float y, float p, boolean o) { }
        T find(String s) { return texts.stream().filter(t -> t.s.equals(s)).findFirst().orElse(null); }
    }

    static final class Fake implements Platform {
        final Set<Input> down = EnumSet.noneOf(Input.class);
        int clicks;
        public String username() { return "Tester"; } public boolean inWorld() { return true; } public String session() { return "Test"; }
        int frames = 100; public int fps() { return frames; } public int ping() { return 20; }
        double px = -0.5; public double x() { return px; } public double y() { return 64; } public double z() { return 10; }
        float yw = 0, pt = -40; public float yaw() { return yw; } public float pitch() { return pt; } float hp = 20; public float health() { return hp; }
        boolean sprint; public boolean sprinting() { return sprint; } public boolean sneaking() { return false; }
        public boolean pressed(Input i) { return down.contains(i); }
        public boolean isOnline(String n) { return false; } public void clickSound(float v) { clicks++; } public void copy(String t) { }
        int[] armor = new int[0]; long time = -1;
        public int[] armorWear() { return armor; } public long worldTime() { return time; }
        float rainy; boolean overworld = true; public float rain() { return rainy; } public boolean overworld() { return overworld; }
        boolean blur = true; public boolean supportsBlur() { return blur; }
        float light = 1; public float ambient() { return light; }
        boolean cooldown = true; public boolean hasAttackCooldown() { return cooldown; } public float attackCooldown() { return -1; }
    }

    static Rec frame(NexoraScreen ui) {
        Rec r = null;
        for (int i = 0; i < 40; i++) { r = new Rec(); ui.render(r, 760, 460, -1, -1, 0.1f); }
        return r;
    }
    static void click(Widgets ui, float x, float y) { ui.mouseDown(x, y, 0); ui.mouseUp(); }
    static boolean clickText(NexoraScreen ui, String label) {
        var t = frame(ui).find(label);
        if (t == null) return false;
        click(ui, t.x() + 2, t.y() + 2);
        return true;
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("nexora-test");
        List<String> log = new ArrayList<>();
        Fake fake = new Fake();
        Nexora nx = new Nexora(fake, dir, log::add);

        Set<String> ids = new HashSet<>();
        for (Module m : nx.modules.all()) {
            check("unique id " + m.id, ids.add(m.id));
            Set<String> s = new HashSet<>();
            for (Setting st : m.settings) check("unique setting " + m.id + "." + st.id, s.add(st.id) && !st.id.matches("enabled|bind|x|y"));
        }
        for (Category c : Category.values()) check("category has modules " + c, !nx.modules.in(c).isEmpty());

        // Persistence round trip through a fresh instance.
        Module jc = nx.modules.get("jump_circles");
        jc.enabled = true; jc.bind.key = 'J';
        ((Setting.Choice) jc.setting("style")).value = "Arcs";
        ((Setting.Slider) jc.setting("size")).set(2.1);
        Setting.Tint tint = (Setting.Tint) jc.setting("color");
        tint.followTheme = false; tint.rgb = 0x123456;
        HudElement keys = (HudElement) nx.modules.get("keystrokes");
        keys.setPosition(0.4f, 0.6f);
        nx.prefs.accent.value = "Green"; nx.prefs.uiScale.value = "Large"; nx.prefs.language.value = "Español";
        nx.prefs.guiKey.key = 'K';
        nx.config.addFriend("Alex");
        nx.config.flush();
        Nexora again = new Nexora(fake, dir, log::add);
        Module jc2 = again.modules.get("jump_circles");
        check("restore enabled + bind", jc2.enabled && jc2.bind.key == 'J');
        check("restore choice + slider", jc2.pick("style").equals("Arcs") && Math.abs(jc2.num("size") - 2.1) < 1e-9);
        check("restore tint", jc2.color("color", 0) == 0xFF123456);
        HudElement k2 = (HudElement) again.modules.get("keystrokes");
        check("restore hud position", k2.fx == 0.4f && k2.fy == 0.6f);
        check("restore preferences", again.prefs.accent.value.equals("Green") && again.prefs.uiScale.value.equals("Large")
                && again.prefs.language.value.equals("Español") && again.prefs.guiKey.key == 'K');
        check("restore friends", again.config.friends.equals(List.of("Alex")));

        // Profiles.
        check("create profile", again.config.create("pvp"));
        again.modules.get("weather").enabled = true; again.config.flush();
        again.config.switchTo("default");
        check("profiles are independent", !again.modules.get("weather").enabled);
        again.config.switchTo("pvp");
        check("profile reload", again.modules.get("weather").enabled);
        check("cannot delete active", !again.config.delete("pvp"));
        again.config.switchTo("default");
        check("delete profile", again.config.delete("pvp") && !again.config.profiles().contains("pvp"));
        check("reject bad names", !again.config.create("../evil") && !again.config.create("") && !again.config.create("DEFAULT"));
        again.config.resetSettings();
        check("reset", !again.modules.get("jump_circles").enabled && again.prefs.accent.value.equals("Purple"));
        again.config.flush();

        // Damaged and outdated files.
        Path pf = dir.resolve("profiles/default.json");
        Files.writeString(pf, "{ not json");
        Nexora broken = new Nexora(fake, dir, log::add);
        check("corrupt file falls back to defaults", !broken.modules.get("jump_circles").enabled);
        check("corrupt file is backed up", Files.exists(dir.resolve("profiles/default.json.broken")));
        Files.writeString(pf, """
            {"version":0,"preferences":{"accent":"Chartreuse","volume":"loud","guiKey":99999},
             "modules":{"jump_circles":{"enabled":"yes","size":500,"style":{},"color":[1]},"fps":{"x":"a","y":2},"gone":{}}}""");
        Nexora odd = new Nexora(fake, dir, log::add);
        check("invalid values ignored or clamped", odd.prefs.accent.value.equals("Purple") && odd.prefs.volume.get() == 0.5
                && odd.prefs.guiKey.key == Keys.RIGHT_SHIFT && odd.modules.get("jump_circles").num("size") <= 3);
        Files.writeString(pf, "[]");
        new Nexora(fake, dir, log::add);
        check("wrong root type survives", true);

        // Counters and stats.
        ClickCounter cc = new ClickCounter();
        for (int i = 0; i < 5; i++) cc.click(1000 + i * 100);
        check("cps counts", cc.cps(1500) == 5);
        check("cps window slides", cc.cps(2150) == 3 && cc.cps(3000) == 0);
        for (int i = 0; i < 500; i++) cc.click(5000);
        check("cps bounded", cc.cps(5001) == 128);
        PlayStats st = new PlayStats();
        LocalDate d = LocalDate.of(2026, 11, 27);
        st.tick(0, d); st.tick(2000, d);
        check("playtime", st.todaySeconds() == 2 && st.streak() == 1);
        st.tick(3000, d.plusDays(1));
        check("streak grows, today resets", st.streak() == 2 && st.todaySeconds() == 1);
        st.tick(4000, d.plusDays(5));
        check("streak breaks", st.streak() == 1);
        st.tick(10_000_000, d.plusDays(5));
        check("sleep is not playtime", st.sessionSeconds() <= 10);

        check("search name", Search.find(nx.modules, "jump", 5).get(0).module().id.equals("jump_circles"));
        check("search description", Search.find(nx.modules, "haze", 5).get(0).module().id.equals("mist"));
        check("search setting", Search.find(nx.modules, "render distance", 5).stream().anyMatch(r -> r.setting() != null && r.module().id.equals("fps_boost")));
        check("facing", HudRenderer.facing(0).equals("South") && HudRenderer.facing(-90).equals("East") && HudRenderer.facing(540).equals("North"));
        boolean colours = true;
        for (int rgb : new int[]{0xFF0000, 0x00FF00, 0x0000FF, 0x8B7CFF, 0xF2C94C, 0x808080}) {
            var m = Class.forName("dev.nexora.core.gui.Widgets");
            var to = m.getDeclaredMethod("rgbToHsb", int.class); to.setAccessible(true);
            var from = m.getDeclaredMethod("hsbToRgb", float.class, float.class, float.class); from.setAccessible(true);
            float[] h = (float[]) to.invoke(null, rgb);
            colours &= (int) from.invoke(null, h[0], h[1], h[2]) == rgb;
        }
        check("colour picker round trip", colours);

        // UI interaction: navigation, cards, toggles, sliders, binds, search.
        Nexora u = new Nexora(fake, Files.createTempDirectory("nexora-ui"), log::add);
        int[] editorOpened = {0};
        NexoraScreen ui = new NexoraScreen(u, new HudRenderer(u), () -> editorOpened[0]++);
        for (var p : NexoraScreen.Page.values()) {
            String label = p.name().equals("HUD") ? "HUD" : p.name().equals("BITCOIN") ? "Bitcoin Larp"
                    : p.name().charAt(0) + p.name().substring(1).toLowerCase();
            check("nav " + p, clickText(ui, label) && ui.page() == p);
            Rec r = frame(ui);
            check("clip balanced " + p, r.clips == 0 && r.rects > 0);
        }
        ui.go(NexoraScreen.Page.MOVEMENT);
        check("expand card", clickText(ui, "Jump Circles") && ui.isExpanded("jump_circles"));
        Module j = u.modules.get("jump_circles");
        check("dropdown option", clickText(ui, "Ripple") && j.pick("style").equals("Ripple"));
        var size = frame(ui).find("Size");
        double before = j.num("size");
        ui.mouseDown(size.x() + 20, size.y() + 15, 0);
        ui.mouseDrag(2000, size.y() + 15); ui.mouseUp();
        check("slider drag clamps to max", j.num("size") == 3 && before != 3);
        var title = frame(ui).find("Jump Circles");
        var kb = frame(ui).find("Keybind");
        var none = frame(ui).texts.stream().filter(t -> t.s().equals("None") && Math.abs(t.y() - kb.y()) < 3).findFirst().orElseThrow();
        click(ui, none.x(), none.y() + 2);
        check("bind capture starts", ui.wantsKeys());
        ui.keyDown('G');
        check("bind captured", j.bind.key == 'G');
        check("module keybind toggles", u.toggleByKey('G') && j.enabled && u.toggleByKey('G') && !j.enabled && !u.toggleByKey(-1));
        // In the 190 wide module list the switch sits 28 from the right edge; names start 10 from the left.
        click(ui, title.x() - 10 + 190 - 18, title.y() + 3);
        check("list switch", j.enabled && ui.isExpanded("jump_circles"));
        check("ui click sound", fake.clicks > 0);

        var search = frame(ui).find("Search modules and settings");
        click(ui, search.x() + 5, search.y() + 3);
        for (char ch : "radius".toCharArray()) ui.charTyped(ch);
        check("search result navigates and expands", clickText(ui, "Weather  ›  Radius")
                && ui.page() == NexoraScreen.Page.WORLD && ui.isExpanded("weather"));

        ui.go(NexoraScreen.Page.SETTINGS);
        check("accent button", clickText(ui, "Cyan") && u.prefs.accent.value.equals("Cyan"));
        check("theme button", clickText(ui, "Obsidian") && u.prefs.theme.value.equals("Obsidian"));
        check("scale button", clickText(ui, "Small") && u.prefs.scaleFactor() < 1);
        var pn = frame(ui).find("New profile name");
        click(ui, pn.x() + 3, pn.y() + 3);
        for (char ch : "alt".toCharArray()) ui.charTyped(ch);
        check("create profile button", clickText(ui, "Create") && u.config.profile().equals("alt"));
        check("load profile button", clickText(ui, "Load") && u.config.profile().equals("default"));
        check("delete needs confirm", clickText(ui, "Delete") && u.config.profiles().contains("alt")
                && clickText(ui, "OK?") && !u.config.profiles().contains("alt"));
        check("reset needs confirm", clickText(ui, "Reset all") && u.prefs.accent.value.equals("Cyan")
                && clickText(ui, "Confirm?") && u.prefs.accent.value.equals("Purple"));
        java.util.List<java.nio.file.Path> opened = new java.util.ArrayList<>();
        u.config.opener = opened::add;
        check("config path is shown", frame(ui).find(u.config.folderPath().substring(0, 6)) != null || frame(ui).find("Saved in") != null);
        check("open folder button", clickText(ui, "Open config folder"));
        for (int i = 0; i < 100 && opened.isEmpty(); i++) Thread.sleep(20);
        check("folder is opened once, and it exists", opened.size() == 1 && java.nio.file.Files.isDirectory(opened.get(0))
                && opened.get(0).toString().equals(u.config.folderPath()));
        u.config.opener = p -> { throw new IllegalStateException("no file manager"); };
        clickText(ui, "Open config folder");
        for (int i = 0; i < 100 && !log.stream().anyMatch(s -> s.contains("no file manager")); i++) Thread.sleep(20);
        check("failure is reported", log.stream().anyMatch(s -> s.contains("Could not open the folder")));
        check("copy path button", clickText(ui, "Copy path"));
        check("language switch", clickText(ui, "Русский") && frame(ui).find("Настройки") != null);
        clickText(ui, "English");

        ui.go(NexoraScreen.Page.FRIENDS);
        var ph = frame(ui).find("Player name");
        click(ui, ph.x() + 3, ph.y() + 3);
        for (char ch : "Buddy".toCharArray()) ui.charTyped(ch);
        ui.keyDown(Keys.ENTER);
        check("add friend", u.config.friends.contains("Buddy"));
        check("remove friend", clickText(ui, "Remove") && u.config.friends.isEmpty());
        ui.go(NexoraScreen.Page.HOME);
        check("home customize opens editor", clickText(ui, "Customize") && editorOpened[0] == 1);
        check("home manage profiles", clickText(ui, "Manage profiles") && ui.page() == NexoraScreen.Page.SETTINGS);
        for (int[] s : new int[][]{{320, 240}, {427, 240}, {1280, 720}}) {
            Rec r = new Rec(); ui.render(r, s[0], s[1], 0, 0, 0.1f);
            check("renders at " + s[0], r.clips == 0);
        }

        // HUD and editor.
        HudRenderer hud = new HudRenderer(u);
        HudEditor ed = new HudEditor(u, hud, () -> { });
        Runnable draw = () -> ed.render(new Rec(), 760, 460, 0, 0, 0.1f, 1000);
        draw.run();
        HudElement f = (HudElement) u.modules.get("fps");
        ed.mouseDown(f.lastX + 3, f.lastY + 3, 0);
        ed.mouseDrag(303, 203); ed.mouseUp(); draw.run();
        check("editor drag", ed.selected() == f && Math.abs(f.lastX - 300) < 1.5f && Math.abs(f.lastY - 200) < 1.5f);
        float x0 = f.lastX;
        ed.keyDown(Keys.RIGHT); draw.run();
        check("editor arrow nudge", Math.abs(f.lastX - x0 - 1) < 0.1f);
        float w0 = f.lastW;
        ed.mouseDown(f.lastX + f.lastW + 1, f.lastY + f.lastH + 1, 0);
        ed.mouseDrag(f.lastX + w0 * 2 + 1, f.lastY + f.lastH); ed.mouseUp(); draw.run();
        check("editor resize", f.scale.get() > 1.5 && f.lastW > w0 * 1.5f);
        ed.mouseDown(f.lastX + 3, f.lastY + 3, 0); ed.mouseDrag(-500, 5000); ed.mouseUp(); draw.run();
        check("editor keeps element on screen", f.lastX == 0 && f.lastY + f.lastH <= 460.01f);

        Rec idle = new Rec(); hud.render(idle, 760, 460, 1, 5000);
        for (int i = 0; i < 3; i++) u.leftClicks.click(6000 + i);
        Rec live = new Rec(); hud.render(live, 760, 460, 1, 6100);
        check("keystrokes widget has all keys", List.of("W", "A", "S", "D", "LMB", "RMB").stream().allMatch(s -> live.find(s) != null));
        check("cps on hud", live.find("3 | 0") != null && live.find("3 CPS") != null);
        check("negative coords floor", live.find("-1") != null);
        for (HudElement e : hud.elements()) e.enabled = false;
        Rec none2 = new Rec(); hud.render(none2, 760, 460, 1, 7000);
        check("disabled hud draws nothing", none2.rects == 0 && none2.texts.isEmpty());

        FeatureTest.run(fake, ui, u);

        EliminationTracker et = new EliminationTracker();
        check("unhit death ignored", !et.confirm(1, true, 5));
        et.hit(1, 10);
        check("alive not confirmed", !et.confirm(1, false, 11));
        check("recent death confirmed once", et.confirm(1, true, 12) && !et.confirm(1, true, 13));
        et.hit(2, 10);
        check("stale hit ignored", !et.confirm(2, true, 500));

        // 1.8.9 key translation (LWJGL 2 scan codes).
        int[][] pairs = {{1, Keys.ESCAPE}, {54, Keys.RIGHT_SHIFT}, {157, Keys.RIGHT_CONTROL}, {42, Keys.LEFT_SHIFT},
                {17, 'W'}, {30, 'A'}, {31, 'S'}, {32, 'D'}, {36, 'J'}, {50, 'M'}, {2, '1'}, {11, '0'}, {57, 32},
                {28, Keys.ENTER}, {14, Keys.BACKSPACE}, {211, Keys.DELETE}, {200, Keys.UP}, {208, Keys.DOWN},
                {203, Keys.LEFT}, {205, Keys.RIGHT}, {59, 290}, {88, 301}, {82, 320}, {73, 329}};
        for (int[] k : pairs) check("legacy key " + k[0], LegacyKeys.toGlfw(k[0]) == k[1]);
        check("legacy unknown keys", LegacyKeys.toGlfw(0) == -1 && LegacyKeys.toGlfw(-5) == -1 && LegacyKeys.toGlfw(999) == -1);
        Set<Integer> targets = new HashSet<>();
        boolean unique = true;
        for (int i = 0; i < 256; i++) if (LegacyKeys.toGlfw(i) >= 0) unique &= targets.add(LegacyKeys.toGlfw(i));
        check("legacy keys map one-to-one", unique);

        // Versions without blur hide the switch rather than showing a dead one.
        ui.go(NexoraScreen.Page.HOME); ui.go(NexoraScreen.Page.SETTINGS);
        check("blur switch shown", frame(ui).find("Background blur") != null);
        fake.blur = false;
        check("blur switch hidden", frame(ui).find("Background blur") == null);
        fake.blur = true;

        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
