package dev.nexora;

import static dev.nexora.CoreTest.check;

import dev.nexora.core.*;
import dev.nexora.core.Module;
import dev.nexora.core.fx.*;
import dev.nexora.core.gui.*;
import dev.nexora.core.hud.*;
import dev.nexora.core.larp.Larp;
import java.nio.file.*;
import java.util.*;

/** Bitcoin Larp and the redesigned menu. */
final class LarpTest {
    static final class Count implements WorldSink {
        int vertices;
        final Set<Integer> layers = new HashSet<>();
        boolean finite = true;
        int layer;
        public void begin(int l) { layer = l; }
        public void end() { }
        public void vertex(float x, float y, float z, float u, float v, int c) {
            vertices++;
            layers.add(layer);
            finite &= Float.isFinite(x + y + z);
        }
    }

    static Count draw(WorldScene scene) {
        WorldView v = new WorldView() {
            @Override public int rainHeight(int x, int z) { return 64; }
        };
        v.y = 65.62; v.feetY = 64; v.onGround = true; v.ticks = 400; v.timeOfDay = 6000; v.cameraZ = -4; v.cameraY = 0.5;
        Count count = new Count();
        scene.render(v, count);
        return count;
    }

    static void run(CoreTest.Fake fake) throws Exception {
        category(fake);
        worldCoins(fake);
        money(fake);
        widgets(fake);
        oldProfiles(fake);
        menu(fake);
    }

    private static Nexora fresh(CoreTest.Fake fake) throws Exception {
        return new Nexora(fake, Files.createTempDirectory("nexora-larp"), s -> { });
    }

    private static void category(CoreTest.Fake fake) throws Exception {
        Nexora n = fresh(fake);
        List<String> ids = new ArrayList<>();
        for (Module m : n.modules.in(Category.BITCOIN)) ids.add(m.id);
        check("bitcoin page holds every coin feature", ids.containsAll(List.of("coins", "coin_crown", "coin_rain", "coin_trail",
                "coin_jump", "coin_hits", "coin_shower", "candles", "larp_wallet", "larp_ticker", "mining_rig", "hodl_timer", "pay_day")));
        check("larp starts switched off", n.modules.in(Category.BITCOIN).stream().noneMatch(m -> m.enabled));
        boolean elsewhere = false;
        for (Module m : n.modules.all()) {
            if (m.category == Category.BITCOIN) continue;
            String words = (m.id + m.name + m.description).toLowerCase(Locale.ROOT);
            elsewhere |= words.contains("coin ") || words.contains("bitcoin") || words.contains("crypto");
            for (Setting s : m.settings)
                if (s instanceof Setting.Choice) elsewhere |= ((Setting.Choice) s).options.contains("Coin Shower");
        }
        check("no bitcoin features left on other pages", !elsewhere);
    }

    private static void worldCoins(CoreTest.Fake fake) throws Exception {
        for (String id : List.of("coins", "coin_crown", "coin_rain", "candles", "coin_trail", "coin_jump", "coin_hits", "coin_shower")) {
            Nexora n = fresh(fake);
            WorldEffects fx = new WorldEffects(n);
            WorldScene scene = new WorldScene(n, fx);
            var self = new WorldEffects.Self(); self.y = 64; self.onGround = true;
            Module m = n.modules.get(id);
            fx.tick(self);
            check("off draws nothing " + id, draw(scene).vertices == 0);
            m.enabled = true;
            for (int i = 0; i < 12; i++) { self.x += 0.3; fx.tick(self); }
            self.onGround = false; self.vy = 0.42; fx.tick(self);
            fx.hit(1, 65, 2);
            fx.eliminated(1, 64, 2);
            for (int i = 0; i < 3; i++) fx.tick(self);
            Count c = draw(scene);
            check("draws " + id, c.vertices > 0 && c.finite && c.vertices % 4 == 0);
            check("coins are solid " + id, id.equals("candles") != c.layers.contains(WorldSink.SOLID));
            n.modules.get("fps_boost").enabled = true;
            fx.tick(self);
            check("fps boost pauses " + id, draw(scene).vertices == 0);
            n.modules.get("fps_boost").enabled = false;
            m.enabled = false;
            for (int i = 0; i < 80; i++) fx.tick(self);
            check("stops " + id, draw(scene).vertices == 0);
        }
        Nexora n = fresh(fake);
        WorldEffects fx = new WorldEffects(n);
        WorldScene scene = new WorldScene(n, fx);
        for (Module m : n.modules.in(Category.BITCOIN)) m.enabled = true;
        var self = new WorldEffects.Self(); self.y = 64; self.onGround = true;
        for (int i = 0; i < 200; i++) {
            self.x += 0.4; self.onGround = i % 8 < 4; self.vy = 0.4; fx.tick(self);
            if (i % 6 == 0) { fx.hit(self.x, 65, 2); fx.eliminated(self.x, 64, 2); }
        }
        // Everything at once stays within a few thousand rectangles.
        check("coin budget " + draw(scene).vertices / 4, draw(scene).vertices / 4 < 40_000);
    }

    private static void money(CoreTest.Fake fake) throws Exception {
        Nexora n = fresh(fake);
        Larp larp = new Larp(n, new Random(7));
        check("chart has history", larp.candles().size() == Larp.CANDLES);
        double start = larp.price();
        larp.advance(1000);
        larp.advance(1000);
        check("price waits for time to pass", larp.price() == start);
        larp.advance(3000);
        check("price moves", larp.price() != start);
        boolean sane = true;
        for (long t = 3000; t < 4_000_000; t += 2000) {
            larp.advance(t);
            for (Larp.Candle c : larp.candles()) sane &= c.low > 20_000 && c.high < 150_000 && c.low <= c.close && c.close <= c.high;
        }
        check("price stays believable", sane && larp.candles().size() == Larp.CANDLES);

        check("starting balance", larp.balance() == 21);
        ((Setting.Choice) n.modules.get("larp_wallet").setting("start")).value = "1000";
        check("chosen balance", larp.balance() == 1000 && Larp.rank(larp.balance()).equals("Whale"));
        check("ranks", Larp.rank(0.5).equals("Shrimp") && Larp.rank(21).equals("Dolphin"));
        check("no rig, no blocks", larp.blocks() == 0);

        larp.eliminated();
        larp.advance(5_000_000);
        check("no pay day while off", larp.popups().isEmpty() && larp.balance() == 1000);
        Module pay = n.modules.get("pay_day");
        pay.enabled = true;
        ((Setting.Toggle) pay.setting("random")).value = false;
        larp.eliminated();
        larp.advance(5_000_100);
        check("elimination pays pretend money", larp.popups().size() == 1 && larp.balance() > 1000 && larp.balance() < 1000.06);
        larp.advance(5_000_100 + Larp.POPUP_MS);
        check("popup goes away", larp.popups().isEmpty());
        ((Setting.Toggle) pay.setting("random")).value = true;
        long t = 6_000_000;
        larp.advance(t);
        boolean surprised = false;
        for (int i = 0; i < 100; i++) { larp.advance(t += 1000); surprised |= !larp.popups().isEmpty(); }
        check("surprise pay day", surprised);
        for (int i = 0; i < 20; i++) larp.eliminated();
        larp.advance(t += 10);
        check("popups are capped", larp.popups().size() <= Larp.MAX_POPUPS);

        n.modules.get("mining_rig").enabled = true;
        for (int i = 0; i < 200; i++) larp.advance(t += 1000);
        check("pretend blocks arrive", larp.blocks() >= 2 && larp.blockProgress() >= 0 && larp.blockProgress() < 1);
    }

    private static void widgets(CoreTest.Fake fake) throws Exception {
        Nexora n = fresh(fake);
        HudRenderer hud = new HudRenderer(n);
        for (HudElement e : n.modules.hud()) e.enabled = false;
        for (String id : List.of("larp_wallet", "larp_ticker", "mining_rig")) {
            HudElement e = (HudElement) n.modules.get(id);
            e.enabled = true;
            e.background.value = false;
            CoreTest.Rec r = new CoreTest.Rec();
            hud.render(r, 760, 460, 0.1f, 1000);
            String tag = id.equals("larp_wallet") ? "FAKE" : "SIM";
            check("always tagged " + id, r.find(tag) != null);
            check("has size " + id, e.lastW >= 100 && e.lastH >= 30);
            e.enabled = false;
        }
        n.modules.get("hodl_timer").enabled = true;
        CoreTest.Rec r = new CoreTest.Rec();
        hud.render(r, 760, 460, 0.1f, 1000);
        check("hodl timer", r.find("HODL") != null);

        Module pay = n.modules.get("pay_day");
        pay.enabled = true;
        ScreenEffects screen = new ScreenEffects(n);
        n.larp.eliminated();
        r = new CoreTest.Rec();
        screen.render(r, 760, 460, 50_000);
        check("popup says fake", r.find("FAKE") != null && r.find("Elimination bonus") != null);
    }

    private static void oldProfiles(CoreTest.Fake fake) throws Exception {
        Path dir = Files.createTempDirectory("nexora-old");
        Files.createDirectories(dir.resolve("profiles"));
        Files.writeString(dir.resolve("profiles/default.json"), "{\"version\":1,\"preferences\":{\"accent\":\"Cyan\"},"
                + "\"modules\":{\"kill_effect\":{\"enabled\":true,\"style\":\"Coin Shower\",\"size\":2.0},"
                + "\"coins\":{\"enabled\":true,\"coin\":\"Litecoin\",\"amount\":7},\"glow\":{\"enabled\":true}}}");
        Nexora n = new Nexora(fake, dir, s -> { });
        Module shower = n.modules.get("coin_shower");
        check("old coin shower carries over", shower.enabled && shower.num("size") == 2.0 && !n.modules.get("kill_effect").enabled);
        Module coins = n.modules.get("coins");
        check("old coins keep their settings", coins.enabled && coins.pick("coin").equals("Litecoin") && coins.num("amount") == 7);
        check("other choices are kept", n.modules.get("glow").enabled && n.prefs.accent.value.equals("Cyan"));
        n.config.flush();
        shower.enabled = false;
        n.config.flush();
        Nexora again = new Nexora(fake, dir, s -> { });
        check("moved only once", !again.modules.get("coin_shower").enabled);
    }

    private static void menu(CoreTest.Fake fake) throws Exception {
        Nexora n = fresh(fake);
        int[] edits = {0};
        NexoraScreen ui = new NexoraScreen(n, new HudRenderer(n), () -> edits[0]++);
        ui.go(NexoraScreen.Page.BITCOIN);
        CoreTest.Rec r = CoreTest.frame(ui);
        check("larp page lists features", r.find("Fake Wallet") != null && r.find("Orbit Coins") != null && r.clips == 0);
        check("all on", CoreTest.clickText(ui, "All on") && n.modules.in(Category.BITCOIN).stream().allMatch(m -> m.enabled));
        check("all off", CoreTest.clickText(ui, "All off") && n.modules.in(Category.BITCOIN).stream().noneMatch(m -> m.enabled));
        check("choose from list", CoreTest.clickText(ui, "Coin Rain") && ui.isExpanded("coin_rain"));
        Module rain = n.modules.get("coin_rain");
        check("state button", CoreTest.clickText(ui, "Disabled") && rain.enabled && CoreTest.clickText(ui, "Enabled") && !rain.enabled);
        check("status bar on every page", Arrays.stream(NexoraScreen.Page.values()).allMatch(p -> {
            ui.go(p);
            return CoreTest.frame(ui).find("FPS") != null && CoreTest.frame(ui).find("100") != null;
        }));
        ui.go(NexoraScreen.Page.HOME);
        rain.enabled = true;
        check("home row opens module", CoreTest.clickText(ui, "Coin Rain") && ui.page() == NexoraScreen.Page.BITCOIN
                && ui.isExpanded("coin_rain"));
        ui.go(NexoraScreen.Page.HOME);
        check("customize on a small screen", CoreTest.clickText(ui, "Customize") && edits[0] == 1);
        check("menu colour is separate from effects", n.prefs.menuAccent() != n.prefs.accentColor());
        n.prefs.menuColor.value = "Match accent";
        check("menu can match accent", n.prefs.menuAccent() == n.prefs.accentColor());
        for (int[] size : new int[][]{{320, 240}, {427, 240}, {480, 320}, {1280, 720}})
            for (var p : NexoraScreen.Page.values()) {
                ui.go(p);
                CoreTest.Rec small = new CoreTest.Rec();
                for (int i = 0; i < 3; i++) { small = new CoreTest.Rec(); ui.render(small, size[0], size[1], 5, 5, 0.1f); }
                float lowest = 0;
                for (var t : small.texts) lowest = Math.max(lowest, t.x());
                check("fits " + size[0] + " " + p, small.clips == 0 && lowest < size[0]);
            }
        // Long settings scroll on their own, without moving the module list.
        ui.go(NexoraScreen.Page.VISUALS);
        ui.reveal(n.modules.get("fps_boost"));
        for (int i = 0; i < 3; i++) { r = new CoreTest.Rec(); ui.render(r, 480, 300, 380, 150, 0.1f); }
        float before = r.find("Drift").y();
        ui.scroll(-20);
        r = new CoreTest.Rec(); ui.render(r, 480, 300, 380, 150, 0.1f);
        check("settings scroll alone", r.find("Drift").y() == before && r.find("Keybind") != null);
    }
}
