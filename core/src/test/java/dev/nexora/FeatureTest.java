package dev.nexora;

import static dev.nexora.CoreTest.check;
import static dev.nexora.CoreTest.clickText;
import static dev.nexora.CoreTest.frame;

import dev.nexora.core.*;
import dev.nexora.core.Module;
import dev.nexora.core.VideoOptions.Option;
import dev.nexora.core.fx.*;
import dev.nexora.core.gui.*;
import dev.nexora.core.hud.*;
import dev.nexora.core.media.*;
import java.nio.file.*;
import java.util.*;

/** World cosmetics, weather, FPS boost, bloom dimming and crosshairs. */
final class FeatureTest {
    static final class Sink implements WorldSink {
        final List<float[]> vertices = new ArrayList<>();
        final List<Integer> layers = new ArrayList<>();
        int open, current;
        boolean finite = true, uvInRange = true;
        public void begin(int layer) { open++; current = layer; layers.add(layer); }
        public void vertex(float x, float y, float z, float u, float v, int argb) {
            finite &= Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z);
            if (current != COLOR && current != SOLID) uvInRange &= u >= 0 && u <= 1 && v >= -1e-3 && v <= 1.001;
            vertices.add(new float[]{x, y, z, u, v, current, argb >>> 24});
        }
        public void end() { open--; }
    }

    static WorldView view(int roof) {
        WorldView v = new WorldView() {
            @Override public int rainHeight(int x, int z) { return roof; }
        };
        v.x = 0.3; v.y = 65.62; v.z = -0.4; v.feetY = 64; v.onGround = true; v.timeOfDay = 3000; v.ticks = 1234; v.partial = 0.4f;
        v.renderChunks = 8;
        return v;
    }

    static final class FakeVideo implements VideoOptions {
        final Map<Option, Integer> values = new EnumMap<>(Option.class);
        int writes, reloads;
        FakeVideo() {
            values.put(Option.RENDER_DISTANCE, 16); values.put(Option.PARTICLES, 0); values.put(Option.GRAPHICS, 1);
            values.put(Option.SMOOTH_LIGHTING, 2); values.put(Option.ENTITY_SHADOWS, 1); values.put(Option.CLOUDS, 2);
            values.put(Option.VSYNC, 1); values.put(Option.FRAME_LIMIT, 60); values.put(Option.ENTITY_DISTANCE, 100);
            values.put(Option.BIOME_BLEND, 2); values.put(Option.TRANSPARENCY, 1);
        }
        public boolean supports(Option o) { return o != Option.ENTITY_SHADOWS; }
        public int read(Option o) { return values.get(o); }
        public void write(Option o, int v) { values.put(o, v); writes++; }
        public int lowest(Option o) {
            return o == Option.PARTICLES ? 2 : o == Option.FRAME_LIMIT ? 260 : o == Option.ENTITY_DISTANCE ? 50 : 0;
        }
        public void applied(Set<Option> changed) { reloads++; }
    }

    static void settle(VideoOverrides v) { for (int i = 0; i < 12; i++) v.tick(); }

    static void run(CoreTest.Fake fake, NexoraScreen ui, Nexora uiState) throws Exception {
        bodyEffects(fake);
        swordParticles(fake);
        nowPlaying(fake);
        speed(fake);
        covers(fake);
        LarpTest.run(fake);
        world(fake);
        suppression();
        video(fake);
        bloom(fake);
        crosshairs(fake, ui, uiState);
    }

    private static void bodyEffects(CoreTest.Fake fake) throws Exception {
        Nexora w = new Nexora(fake, Files.createTempDirectory("nexora-fx"), s -> { });
        WorldEffects fx = new WorldEffects(w);
        WorldScene scene = new WorldScene(w, fx);
        var self = new WorldEffects.Self(); self.onGround = true; self.holdingSword = true; self.y = 64;
        for (int i = 0; i < 20; i++) { self.x += 0.2; self.swinging = i % 10 < 4; fx.tick(self); }
        fx.hit(2, 65, 2); fx.eliminated(2, 64, 2);
        check("disabled effects draw nothing", draw(scene, 64).vertices.isEmpty() && !scene.active());

        Module trail = w.modules.get("motion_trail");
        trail.enabled = true;
        for (String style : List.of("Ribbon", "Lines")) {
            choose(trail, "style", style);
            fx.clear();
            self.x = -3; self.z = 2;
            for (int i = 0; i < 30; i++) { self.x += 0.2; fx.tick(self); }
            solidCheck("trail " + style, draw(scene, 64));
            for (int i = 0; i < 30; i++) fx.tick(self);
            check("trail fades " + style, draw(scene, 64).vertices.isEmpty());
        }
        for (int i = 0; i < 10; i++) { self.x += 0.2; fx.tick(self); }
        self.x += 40; fx.tick(self);
        check("teleport drops the trail", draw(scene, 64).vertices.isEmpty());
        for (int i = 0; i < 10; i++) { self.x += 0.2; fx.tick(self); }
        WorldView unseen = view(64); unseen.bodyVisible = false;
        Sink none = new Sink(); scene.render(unseen, none);
        check("hidden body has no trail", none.vertices.isEmpty());
        trail.enabled = false;
        fx.clear();

        Module glow = w.modules.get("glow");
        glow.enabled = true;
        for (String style : List.of("Orbs", "Rings", "Helix")) {
            choose(glow, "style", style);
            solidCheck("aura " + style, draw(scene, 64));
        }
        glow.enabled = false;

        Module blade = w.modules.get("blade");
        blade.enabled = true;
        for (String style : List.of("Arc", "Sparks")) {
            if (!((Setting.Choice) blade.setting("style")).options.contains(style)) continue;
            choose(blade, "style", style);
            swing(fx, self);
            solidCheck("swing " + style, draw(scene, 64));
            expire(fx, self);
            check("swing ends " + style, draw(scene, 64).vertices.isEmpty());
        }
        blade.enabled = false;

        Module hits = w.modules.get("hit_effects");
        hits.enabled = true;
        for (String style : ((Setting.Choice) hits.setting("style")).options) {
            choose(hits, "style", style);
            fx.hit(2, 65.2, 3);
            solidCheck("hit " + style, draw(scene, 64));
            expire(fx, self);
            check("hit ends " + style, draw(scene, 64).vertices.isEmpty());
        }
        for (int i = 0; i < 100; i++) fx.hit(2, 65.2, 3);
        check("bursts are capped", draw(scene, 64).vertices.size() < 40_000);
        self.hidden = true;
        expire(fx, self);
        check("bursts expire while hidden", !scene.active() || draw(scene, 64).vertices.isEmpty());
        self.hidden = false;
        hits.enabled = false;

        Module kills = w.modules.get("kill_effect");
        kills.enabled = true;
        for (String style : ((Setting.Choice) kills.setting("style")).options) {
            choose(kills, "style", style);
            fx.eliminated(3, 64, 3);
            expire(fx, self, 6);
            Sink s = draw(scene, 64);
            solidCheck("kill " + style, s);
            check("light styles use no solid coins " + style, !s.layers.contains(WorldSink.SOLID));
            expire(fx, self);
            check("kill ends " + style, draw(scene, 64).vertices.isEmpty());
        }
        kills.enabled = false;

        Module coins = w.modules.get("coins");
        coins.enabled = true;
        for (String type : List.of("Mixed", "Bitcoin", "Litecoin")) {
            choose(coins, "coin", type);
            Sink s = draw(scene, 64);
            solidCheck("coins " + type, s);
            check("coins are solid " + type, s.layers.get(0) == WorldSink.SOLID
                    && s.vertices.stream().filter(p -> p[5] == WorldSink.SOLID).allMatch(p -> p[6] == 255));
        }
        WorldView early = view(64), late = view(64); late.ticks += 15;
        Sink one = new Sink(), two = new Sink(); scene.render(early, one); scene.render(late, two);
        check("coins move", !Arrays.equals(one.vertices.get(0), two.vertices.get(0)));

        // Third person: the camera is behind and above the eyes, and shapes turn towards it.
        for (String style : List.of("Orbs", "Helix")) {
            choose(glow, "style", style);
            glow.enabled = true; coins.enabled = false;
            WorldView behind = view(64); behind.cameraY = 0.8; behind.cameraZ = -4;
            Sink s = new Sink(); scene.render(behind, s);
            check("faces third person camera " + style, !s.vertices.isEmpty() && facing(s, 0, 0.8, -4));
        }

        for (Module m : w.modules.all()) m.enabled = true;
        max(w, fx, self, scene);
        fx.hit(2, 65, 2); fx.eliminated(2, 64, 2);
        w.modules.get("fps_boost").enabled = true;
        fx.tick(self);
        check("fps boost pauses effects", !scene.active());
    }

    private static void swordParticles(CoreTest.Fake fake) throws Exception {
        Nexora w = new Nexora(fake, Files.createTempDirectory("nexora-sword"), s -> { });
        WorldEffects fx = new WorldEffects(w);
        WorldScene scene = new WorldScene(w, fx);
        Module m = w.modules.get("sword_fx");
        check("sword particles replaced by default", m.enabled);
        var self = new WorldEffects.Self();
        Map<WorldEffects.Vanilla, String> toggles = Map.of(WorldEffects.Vanilla.CRIT, "crit",
                WorldEffects.Vanilla.ENCHANTED_HIT, "enchant", WorldEffects.Vanilla.SWEEP, "sweep",
                WorldEffects.Vanilla.DAMAGE_HEART, "hearts");
        for (WorldEffects.Vanilla kind : WorldEffects.Vanilla.values()) {
            m.enabled = false;
            check("original kept when off " + kind, !fx.replaces(kind, 1, 65, 3));
            m.enabled = true;
            ((Setting.Toggle) m.setting(toggles.get(kind))).value = false;
            check("original kept when unticked " + kind, !fx.replaces(kind, 1, 65, 3) && draw(scene, 64).vertices.isEmpty());
            ((Setting.Toggle) m.setting(toggles.get(kind))).value = true;
            check("original suppressed " + kind, fx.replaces(kind, 1, 65, 3));
            fx.tick(self);
            Sink one = draw(scene, 64);
            if (kind == WorldEffects.Vanilla.DAMAGE_HEART) check("hearts are only hidden", one.vertices.isEmpty());
            else {
                solidCheck("sword " + kind, one);
                check("faces camera " + kind, facing(one));
                // A real hit asks for many particles close together: still one effect.
                boolean all = true;
                for (int i = 0; i < 48; i++) all &= fx.replaces(kind, 1 + (i % 5) * 0.1, 65 + (i % 3) * 0.2, 3);
                check("one effect per hit " + kind, all && draw(scene, 64).vertices.size() == one.vertices.size());
                fx.replaces(kind, 9, 65, 3);
                check("separate targets " + kind, draw(scene, 64).vertices.size() > one.vertices.size());
            }
            expire(fx, self);
            check("sword effect ends " + kind, draw(scene, 64).vertices.isEmpty());
        }
        w.modules.get("fps_boost").enabled = true;
        check("paused effects keep originals", !fx.replaces(WorldEffects.Vanilla.CRIT, 1, 65, 3));
    }

    private static void nowPlaying(CoreTest.Fake fake) throws Exception {
        long t = 1_000_000;
        String line = "Playing\t61.5\t200\t" + base64("Caf\u00e9 \u00a7cSong") + "\t" + base64("\u041c\u0443\u0437\u044b\u043a\u0430");
        NowPlaying w = MediaReader.windows(line, t);
        check("windows reading", w.status == NowPlaying.Status.PLAYING && w.title.equals("Caf\u00e9 cSong")
                && w.artist.equals("\u041c\u0443\u0437\u044b\u043a\u0430") && w.position == 61.5 && w.duration == 200);
        check("position runs while playing", Math.abs(w.positionAt(t + 2000) - 63.5) < 1e-9);
        check("stale reading stops counting", w.positionAt(t + 90_000) == 66.5);
        NowPlaying paused = MediaReader.windows(line.replace("Playing", "Paused"), t);
        check("paused stays put", paused.positionAt(t + 3000) == 61.5);
        check("windows none and error", MediaReader.windows("none", t).status == NowPlaying.Status.NOTHING
                && MediaReader.windows("error", t).status == NowPlaying.Status.UNAVAILABLE);
        check("noise ignored", MediaReader.windows("WARNING: something", t) == null
                && MediaReader.windows("Playing\t1\t2\t!!\t??", t) == null);
        check("stopped is nothing", MediaReader.windows(line.replace("Playing", "Stopped"), t).status == NowPlaying.Status.NOTHING);
        NowPlaying mac = MediaReader.mac("playing\t12,5\t185000\tSong, Part 2\tArtist", t);
        check("mac reading", mac.position == 12.5 && Math.abs(mac.duration - 185) < 1e-9 && mac.title.equals("Song, Part 2"));
        NowPlaying linux = MediaReader.linux("Paused\t5000000\t240000000\tTrack\tBand", t);
        check("linux reading", Math.abs(linux.position - 5) < 1e-9 && Math.abs(linux.duration - 240) < 1e-9);
        check("linux missing numbers", MediaReader.linux("Playing\t\t\tTrack\tBand", t).duration == 0);
        check("position never passes the end", new NowPlaying(NowPlaying.Status.PLAYING, "a", "b", 999, 100, t).positionAt(t + 4000) == 100);
        check("time text", NowPlaying.time(65).equals("1:05") && NowPlaying.time(3725).equals("1:02:05"));

        // The real process handling, with a stand-in for the helper program.
        List<String> noises = new ArrayList<>();
        if (!System.getProperty("os.name").startsWith("Windows")) {
            waitFor(new SystemMediaSource(SystemMediaSource.Os.LINUX,
                    List.of("sh", "-c", "printf 'Playing\\t1000000\\t9000000\\tOne\\tTwo\\n'"), noises::add),
                    NowPlaying.Status.PLAYING, "polled helper");
            waitFor(new SystemMediaSource(SystemMediaSource.Os.LINUX, List.of("sh", "-c", "exit 1"), noises::add),
                    NowPlaying.Status.NOTHING, "player closed");
            waitFor(new SystemMediaSource(SystemMediaSource.Os.LINUX, List.of("/no/such/helper"), noises::add),
                    NowPlaying.Status.UNAVAILABLE, "helper missing");
            waitFor(new SystemMediaSource(SystemMediaSource.Os.WINDOWS,
                    List.of("sh", "-c", "cat >/dev/null; echo '" + line.replace("\t", "'\"$(printf '\\t')\"'") + "'; sleep 2"), noises::add),
                    NowPlaying.Status.PLAYING, "streaming helper gets the script");
            waitFor(new SystemMediaSource(SystemMediaSource.Os.WINDOWS, List.of("sh", "-c", "cat >/dev/null; echo error"), noises::add),
                    NowPlaying.Status.UNAVAILABLE, "streaming helper failure");
        }

        Nexora n = new Nexora(fake, Files.createTempDirectory("nexora-music"), s -> { });
        int[] asked = {0};
        NowPlaying[] now = {NowPlaying.of(NowPlaying.Status.NOTHING)};
        n.media = new MediaSource() {
            public NowPlaying current() { asked[0]++; return now[0]; }
            public String help() { return "help"; }
        };
        for (var e : n.modules.hud()) e.enabled = false;
        HudRenderer hud = new HudRenderer(n);
        HudElement music = (HudElement) n.modules.get("spotify");
        check("spotify green by default", music.tint.resolve(0xFF123456) == 0xFF1ED760);
        List<String> words = new ArrayList<>();
        Canvas canvas = new CoreTest.Rec() {
            @Override public void text(String value, float x, float y, float size, int argb) {
                super.text(value, x, y, size, argb);
                words.add(value);
            }
        };
        hud.render(canvas, 480, 270, 0.016f, 5000);
        check("off means nothing runs", asked[0] == 0);
        music.enabled = true;
        hud.render(canvas, 480, 270, 0.016f, 5000);
        check("honest idle text", asked[0] == 1 && words.contains("Nothing playing"));
        now[0] = new NowPlaying(NowPlaying.Status.PLAYING, "Real Song", "Real Artist", 30, 200, System.currentTimeMillis());
        words.clear();
        hud.render(canvas, 480, 270, 0.016f, 5016);
        check("shows the track", words.containsAll(List.of("Real Song", "Real Artist", "3:20")) && music.lastH == 46);
        ((Setting.Toggle) music.setting("hide")).value = true;
        now[0] = NowPlaying.of(NowPlaying.Status.NOTHING);
        words.clear();
        hud.render(canvas, 480, 270, 0.016f, 5032);
        check("can hide when idle", words.isEmpty() && music.lastW == 0);
    }

    private static String base64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static void waitFor(SystemMediaSource source, NowPlaying.Status wanted, String name) throws Exception {
        NowPlaying.Status seen = null;
        for (int i = 0; i < 300; i++) {
            seen = source.current().status;
            if (seen == wanted) break;
            Thread.sleep(10);
        }
        check(name + " (" + seen + ")", seen == wanted);
    }

    private static void speed(CoreTest.Fake fake) throws Exception {
        var batch = new dev.nexora.core.gui.QuadBatch();
        batch.add(0, 0, 0, 5, -1, -1);
        batch.add(0, 0, 5, 5, 0, 0);
        check("empty rectangles skipped", batch.isEmpty());
        for (int i = 0; i < 5000; i++) batch.add(i, 10, i + 2, 12 + i % 3, 0xFF000000 | i, 0x80000000 | i);
        check("batch bounds", batch.count() == 5000 && batch.left() == 0 && batch.top() == 10
                && batch.right() == 5001 && batch.bottom() == 14);
        int[] taken = batch.take();
        check("batch keeps order", taken.length == 30_000 && taken[0] == 0 && taken[4999 * 6] == 4999
                && taken[1 * 6 + 4] == (0xFF000000 | 1) && batch.isEmpty());
        batch.add(7, 8, 9, 10, -1, -1);
        check("batch reuse resets bounds", batch.left() == 7 && batch.bottom() == 10 && taken[0] == 0);

        // A player already on low graphics, but capped by VSync and a 60 FPS limit.
        Nexora n = new Nexora(fake, Files.createTempDirectory("nexora-speed"), s -> { });
        FakeVideo game = new FakeVideo();
        for (Option o : Option.values()) game.values.put(o, o == Option.PARTICLES ? 2 : o == Option.ENTITY_DISTANCE ? 50 : 0);
        game.values.put(Option.RENDER_DISTANCE, 4); game.values.put(Option.VSYNC, 1); game.values.put(Option.FRAME_LIMIT, 60);
        Map<Option, Integer> own = new EnumMap<>(game.values);
        VideoOverrides video = new VideoOverrides(n, game, Files.createTempDirectory("nexora-speed-video"), s -> { });
        n.modules.get("fps_boost").enabled = true;
        settle(video);
        check("boost removes the frame caps", game.values.get(Option.VSYNC) == 0 && game.values.get(Option.FRAME_LIMIT) == 260);
        check("boost counts real changes", n.videoChanges == 2);
        n.modules.get("fps_boost").enabled = false;
        settle(video);
        check("caps come back", game.values.equals(own) && n.videoChanges == 0);
    }

    private static byte[] picture(int w, int h, String format) throws Exception {
        var image = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        g.setColor(java.awt.Color.RED); g.fillRect(0, 0, w / 2, h);
        g.setColor(java.awt.Color.BLUE); g.fillRect(w / 2, 0, w - w / 2, h);
        g.dispose();
        var out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, format, out);
        return out.toByteArray();
    }

    private static void covers(CoreTest.Fake fake) throws Exception {
        byte[] png = picture(300, 300, "png");
        Artwork art = Artwork.decode(png);
        check("png cover", art != null && art.pixels(64).length == 4096);
        int[] small = art.pixels(10);
        check("cover colours kept", small[0] == 0xFFFF0000 && small[9] == 0xFF0000FF);
        Artwork wide = Artwork.decode(picture(600, 300, "jpg"));
        check("jpeg cover cropped to a square", wide != null && (wide.pixels(10)[0] >> 16 & 255) > 200
                && (wide.pixels(10)[9] & 255) > 200);
        check("bad covers rejected", Artwork.decode(new byte[]{1, 2, 3}) == null && Artwork.decode(null) == null
                && Artwork.decode(new byte[Artwork.MAX_BYTES + 1]) == null && Artwork.decode(picture(5000, 2, "png")) == null);

        check("spotify covers allowed", "https://i.scdn.co/image/ab67".equals(CoverDownload.allowed("https://i.scdn.co/image/ab67"))
                && "https://i.scdn.co/image/ab67".equals(CoverDownload.allowed("https://open.spotify.com/image/ab67")));
        for (String bad : new String[]{"http://i.scdn.co/image/a", "https://evil.example/image/a", "file:///etc/passwd",
                "https://i.scdn.co.evil.example/a", "https://user@i.scdn.co/a", "https://i.scdn.co:8080/a", "not a url", ""})
            check("cover address refused " + bad, CoverDownload.allowed(bad) == null);

        NowPlaying mac = MediaReader.mac("playing\t1\t185000\tSong\tArtist\thttps://i.scdn.co/image/x", 0);
        check("mac cover address", mac.artist.equals("Artist") && mac.artUrl.equals("https://i.scdn.co/image/x"));
        String cover = "cover\t" + Base64.getEncoder().encodeToString(png);
        check("windows cover line", Arrays.equals(MediaReader.windowsCover(cover), png)
                && MediaReader.windowsCover("none") == null && MediaReader.windowsCover("cover\t!!") == null);
        check("windows script sends covers", MediaScripts.WINDOWS.contains("'cover' + [char]9")
                && MediaScripts.WINDOWS.contains("-replace '\\s+', ' '"));

        if (!System.getProperty("os.name").startsWith("Windows")) {
            // A stand-in Windows helper: a song, its cover, then a different song without one.
            Path dir = Files.createTempDirectory("nexora-cover");
            Path answers = dir.resolve("answers");
            String first = "Playing\t1\t100\t" + base64("One") + "\t" + base64("A");
            String second = "Playing\t1\t100\t" + base64("Two") + "\t" + base64("A");
            Files.write(answers, (first + "\n" + cover + "\n" + first + "\n").getBytes());
            Path later = dir.resolve("later");
            Files.write(later, (second + "\n").getBytes());
            SystemMediaSource source = new SystemMediaSource(SystemMediaSource.Os.WINDOWS, List.of("sh", "-c",
                    "cat >/dev/null; cat '" + answers + "'; sleep 1; cat '" + later + "'; sleep 3"), s -> { });
            check("cover stays with its song", waitUntil(source, r -> r.title.equals("One") && r.art != null));
            check("next song drops the old cover", waitUntil(source, r -> r.title.equals("Two") && r.art == null));

            int[] downloads = {0};
            SystemMediaSource linux = new SystemMediaSource(SystemMediaSource.Os.LINUX, List.of("sh", "-c",
                    "printf 'Playing\\t1\\t9000000\\tOne\\tTwo\\thttps://i.scdn.co/image/x\\n'"), s -> { });
            linux.downloader = address -> { downloads[0]++; return png; };
            check("linux cover downloaded", waitUntil(linux, r -> r.art != null));
            for (int i = 0; i < 130; i++) { linux.current(); Thread.sleep(10); }
            check("each cover downloaded once", downloads[0] == 1);
        }

        Nexora n = new Nexora(fake, Files.createTempDirectory("nexora-art"), s -> { });
        NowPlaying song = new NowPlaying(NowPlaying.Status.PLAYING, "Song", "Artist", 1, 100, 0).withArt(art);
        n.media = new MediaSource() {
            public NowPlaying current() { return song; }
            public String help() { return ""; }
        };
        for (var e : n.modules.hud()) e.enabled = e.id.equals("spotify");
        HudRenderer hud = new HudRenderer(n);
        CoreTest.Rec with = new CoreTest.Rec(), without = new CoreTest.Rec();
        with.px = without.px = 0.5f;
        hud.render(with, 480, 270, 0.016f, 0);
        ((Setting.Toggle) n.modules.get("spotify").setting("cover")).value = false;
        hud.render(without, 480, 270, 0.016f, 0);
        check("cover drawn and can be turned off", with.rects != without.rects);
        // A two-colour picture merges into a few rectangles per row.
        check("flat areas are merged", with.rects < 1000);
    }

    private static boolean waitUntil(SystemMediaSource source, java.util.function.Predicate<NowPlaying> wanted) throws Exception {
        for (int i = 0; i < 400; i++) {
            if (wanted.test(source.current())) return true;
            Thread.sleep(10);
        }
        return false;
    }

    private static void max(Nexora w, WorldEffects fx, WorldEffects.Self self, WorldScene scene) {
        w.modules.get("fps_boost").enabled = false;
        for (int i = 0; i < 60; i++) {
            self.x += 0.2; self.swinging = i % 2 == 0; fx.tick(self);
            if (i % 3 == 0) fx.hit(2, 65, 2);
            if (i % 15 == 0) fx.eliminated(2, 64, 2);
        }
        Sink s = draw(scene, 60);
        System.out.println("quads with every effect on: " + scene.quads());
        check("busiest frame stays bounded", s.finite && s.open == 0 && scene.quads() < 40_000);
    }

    private static Sink draw(WorldScene scene, int roof) {
        Sink s = new Sink(); scene.render(view(roof), s); return s;
    }

    private static void solidCheck(String name, Sink s) {
        check("draws " + name, !s.vertices.isEmpty() && s.vertices.size() % 4 == 0 && s.finite && s.open == 0 && s.uvInRange);
    }

    private static void choose(Module m, String setting, String value) {
        ((Setting.Choice) m.setting(setting)).value = value;
    }

    private static void swing(WorldEffects fx, WorldEffects.Self self) {
        self.swinging = false; fx.tick(self);
        self.swinging = true; fx.tick(self);
        self.swinging = false; fx.tick(self);
    }

    private static void expire(WorldEffects fx, WorldEffects.Self self) { expire(fx, self, 60); }

    private static void expire(WorldEffects fx, WorldEffects.Self self, int ticks) {
        for (int i = 0; i < ticks; i++) fx.tick(self);
    }

    private static void world(CoreTest.Fake fake) throws Exception {
        Nexora w = new Nexora(fake, Files.createTempDirectory("nexora-world"), s -> { });
        WorldEffects fx = new WorldEffects(w);
        WorldScene scene = new WorldScene(w, fx);
        Sink idle = new Sink(); scene.render(view(64), idle);
        check("idle world draws nothing", idle.layers.isEmpty() && !scene.active());

        for (String id : List.of("sky", "sun_rays", "mist", "drift")) {
            w.modules.get(id).enabled = true;
            Sink s = new Sink(); scene.render(view(64), s);
            check("world draws " + id, !s.vertices.isEmpty() && s.vertices.size() % 4 == 0 && s.finite && s.open == 0);
            check("front faces viewer " + id, facing(s));
            check("inside view range " + id, s.vertices.stream().allMatch(p -> Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]) < 8 * 16 * 1.4));
            w.modules.get(id).enabled = false;
        }
        w.modules.get("sun_rays").enabled = true;
        WorldView night = view(64); night.timeOfDay = 18000;
        Sink dark = new Sink(); scene.render(night, dark);
        check("no sun beams at night", dark.vertices.isEmpty());
        WorldView morning = view(64); morning.timeOfDay = 1000;
        Sink east = new Sink(); scene.render(morning, east);
        check("morning sun is in the east", east.vertices.stream().mapToDouble(p -> p[0]).average().orElse(0) > 20);
        w.modules.get("sun_rays").enabled = false;
        check("noon is overhead", SkyMath.celestialAngle(6000, 0) < 0.001f || SkyMath.celestialAngle(6000, 0) > 0.999f);
        check("ambient light", SkyMath.ambient(15, 0, 6000) > 0.99f && SkyMath.ambient(15, 0, 18000) < 0.25f
                && SkyMath.ambient(0, 15, 18000) > 0.99f);

        // Jump circles are real geometry, appear on a jump and expire.
        Module jc = w.modules.get("jump_circles");
        jc.enabled = true;
        var self = new WorldEffects.Self(); self.onGround = true; self.y = 64;
        for (String style : List.of("Ring", "Double", "Ripple", "Arcs")) {
            ((Setting.Choice) jc.setting("style")).value = style;
            self.onGround = true; self.vy = 0; for (int i = 0; i < 40; i++) fx.tick(self);
            self.onGround = false; self.vy = 0.42; fx.tick(self);
            Sink s = new Sink(); scene.render(view(64), s);
            check("jump circle " + style, !s.vertices.isEmpty() && s.vertices.stream().allMatch(p -> Math.abs(p[1] - (64.04 - 65.62)) < 0.01));
            self.vy = 0; for (int i = 0; i < 40; i++) fx.tick(self);
            Sink gone = new Sink(); scene.render(view(64), gone);
            check("jump circle ends " + style, gone.vertices.isEmpty());
        }
        jc.enabled = false;

        Module weather = w.modules.get("weather");
        weather.enabled = true;
        for (String type : List.of("Rain", "Snow")) {
            ((Setting.Choice) weather.setting("type")).value = type;
            for (long tick : new long[]{0, 31, 511, 100000}) {
                WorldView v = view(60); v.ticks = tick;
                Sink s = new Sink(); scene.render(v, s);
                check(type + " uses game texture " + tick, s.layers.contains(type.equals("Snow") ? WorldSink.SNOW : WorldSink.RAIN)
                        && s.uvInRange && s.finite && !s.vertices.isEmpty() && s.open == 0);
            }
        }
        Sink indoors = new Sink(); scene.render(view(90), indoors);
        check("no weather under a high roof", indoors.vertices.stream().noneMatch(p -> p[5] != WorldSink.COLOR && p[5] != WorldSink.SOLID));
        Sink roofed = new Sink(); scene.render(view(68), roofed);
        check("weather stays above the roof", roofed.vertices.stream().filter(p -> p[5] != WorldSink.COLOR && p[5] != WorldSink.SOLID).allMatch(p -> p[1] >= 68 - 65.62 - 0.01));

        for (Module m : w.modules.all()) m.enabled = true;
        check("fps boost pauses world", !scene.active());
        w.modules.get("fps_boost").enabled = false;
        Sink all = new Sink(); scene.render(view(60), all);
        check("everything together", all.finite && all.open == 0 && scene.quads() < 20000);
    }

    private static boolean facing(Sink s) { return facing(s, 0, 0, 0); }

    /** Counter-clockwise as seen from the camera. */
    private static boolean facing(Sink s, double cx, double cy, double cz) {
        for (int i = 0; i < s.vertices.size(); i += 4) {
            float[] a = s.vertices.get(i), b = s.vertices.get(i + 1), c = s.vertices.get(i + 2), d = s.vertices.get(i + 3);
            double ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2], vx = d[0] - b[0], vy = d[1] - b[1], vz = d[2] - b[2];
            double dot = (uy * vz - uz * vy) * ((a[0] + c[0]) / 2 - cx) + (uz * vx - ux * vz) * ((a[1] + c[1]) / 2 - cy)
                    + (ux * vy - uy * vx) * ((a[2] + c[2]) / 2 - cz);
            if (dot > 1e-3) return false;
        }
        return true;
    }

    private static void suppression() {
        float[] game = {0.8f};
        WeatherSuppressor.Rain rain = new WeatherSuppressor.Rain() {
            public float get() { return game[0]; }
            public void set(float v) { game[0] = v; }
        };
        WeatherSuppressor w = new WeatherSuppressor();
        w.tick(false, rain); check("weather untouched when off", game[0] == 0.8f);
        w.tick(true, rain); w.tick(true, rain); check("real rain hidden", game[0] == 0);
        w.tick(false, rain); check("real rain restored", game[0] == 0.8f);
        w.tick(true, rain); game[0] = 0.5f; w.tick(true, rain); w.tick(false, rain);
        check("newer server value restored", game[0] == 0.5f);
        w.tick(true, rain); w.forget(); w.tick(false, rain);
        check("old world value not carried over", game[0] == 0);
    }

    private static void video(CoreTest.Fake fake) throws Exception {
        Path dir = Files.createTempDirectory("nexora-video");
        Nexora nx = new Nexora(fake, dir, s -> { });
        FakeVideo game = new FakeVideo();
        Map<Option, Integer> original = new EnumMap<>(game.values);
        VideoOverrides v = new VideoOverrides(nx, game, dir, s -> { });
        settle(v);
        check("video untouched by default", game.writes == 0 && !Files.exists(dir.resolve("video-backup.json")));
        check("unsupported option hidden", !nx.modules.get("fps_boost").setting("shadows").isVisible());

        Module boost = nx.modules.get("fps_boost");
        boost.enabled = true; v.tick(); v.tick();
        check("waits for settings to settle", game.writes == 0);
        settle(v);
        check("boost lowers settings", game.read(Option.RENDER_DISTANCE) == 6 && game.read(Option.PARTICLES) == 2
                && game.read(Option.GRAPHICS) == 0 && game.read(Option.SMOOTH_LIGHTING) == 0 && game.read(Option.CLOUDS) == 0);
        check("unsupported option untouched", game.read(Option.ENTITY_SHADOWS) == 1);
        check("backup written", Files.exists(dir.resolve("video-backup.json")));
        int writes = game.writes;
        settle(v); check("no repeated writes", game.writes == writes && game.reloads == 1);
        ((Setting.Slider) boost.setting("distance")).set(8); settle(v);
        check("slider raises own cap", game.read(Option.RENDER_DISTANCE) == 8);
        game.values.put(Option.RENDER_DISTANCE, 4); settle(v);
        check("player may go lower", game.read(Option.RENDER_DISTANCE) == 4);
        ((Setting.Toggle) boost.setting("particles")).value = false; settle(v);
        check("unticking restores one setting", game.read(Option.PARTICLES) == 0);

        // Restart while boosted: the backup survives and still restores the player's values.
        VideoOverrides again = new VideoOverrides(nx, game, dir, s -> { });
        boost.enabled = false; settle(again);
        check("restore after restart", game.values.equals(original) && !Files.exists(dir.resolve("video-backup.json")));

        game.values.put(Option.RENDER_DISTANCE, 4);
        boost.enabled = true; settle(again);
        check("never raises render distance", game.read(Option.RENDER_DISTANCE) == 4);
        boost.enabled = false; settle(again);
        game.values.put(Option.RENDER_DISTANCE, 16);

        Module noClouds = nx.modules.get("no_clouds");
        noClouds.enabled = true; settle(again);
        check("clouds toggle alone", game.read(Option.CLOUDS) == 0 && game.read(Option.RENDER_DISTANCE) == 16);
        boost.enabled = true; settle(again); boost.enabled = false; settle(again);
        check("clouds stay off after boost", game.read(Option.CLOUDS) == 0);
        noClouds.enabled = false; settle(again);
        check("clouds come back", game.values.equals(original));
    }

    private static void bloom(CoreTest.Fake fake) throws Exception {
        Nexora nx = new Nexora(fake, Files.createTempDirectory("nexora-bloom"), s -> { });
        fake.light = 1;
        check("full bloom by day", Math.abs(nx.glowScale(1000) - 1) < 0.001f);
        fake.light = 0.2f;
        float soon = nx.glowScale(1016), later = soon;
        for (int i = 1; i <= 200; i++) later = nx.glowScale(1016 + i * 16);
        check("bloom eases down at night", soon > 0.9f && Math.abs(later - 0.25f) < 0.01f);
        CoreTest.Rec dim = new CoreTest.Rec(), bright = new CoreTest.Rec();
        new ScreenEffects(nx).render(dim, 760, 460, 10_000);
        nx.modules.get("bloom").enabled = true;
        new ScreenEffects(nx).render(bright, 760, 460, 10_000);
        check("edge glow off by default", dim.rects == 0 && bright.rects == 0);
        ((Setting.Toggle) nx.modules.get("bloom").setting("edge")).value = true;
        nx.modules.get("hit_marker").enabled = true;
        ScreenEffects se = new ScreenEffects(nx); se.hit(100);
        CoreTest.Rec sc = new CoreTest.Rec(); se.render(sc, 760, 460, 110);
        check("screen effects draw", sc.rects > 40);
        fake.light = 1;
    }

    private static void crosshairs(CoreTest.Fake fake, NexoraScreen ui, Nexora nx) throws Exception {
        Module m = nx.modules.get("crosshair");
        m.reset();
        for (String name : Crosshairs.PRESETS) {
            Setting.Pixels p = Crosshairs.preset(name);
            check("preset has pixels " + name, !p.isEmpty());
            boolean sideways = true;
            for (int y = 0; y < p.size; y++) for (int x = 0; x < p.size; x++) sideways &= p.get(x, y) == p.get(p.size - 1 - x, y);
            check("preset is centred " + name, sideways);
        }
        CrosshairArt art = new CrosshairArt(nx);
        CoreTest.Rec off = new CoreTest.Rec(); art.render(off, 760, 460);
        check("crosshair off draws nothing", off.rects == 0 && !art.replacesVanilla());

        ui.go(NexoraScreen.Page.CROSSHAIR);
        check("crosshair page", frame(ui).find("Use my crosshair") != null && frame(ui).clips == 0);
        check("pick preset", clickText(ui, "Circle Dot") && m.pick("style").equals("Circle Dot"));
        check("copy preset to slot", clickText(ui, "Slot 2") && m.pick("style").equals("Custom 2"));
        Setting.Pixels two = (Setting.Pixels) m.setting("custom2");
        check("slot holds the copy", two.save().equals(Crosshairs.preset("Circle Dot").save()));
        check("overwrite asks first", clickText(ui, "Circle") && clickText(ui, "Slot 2") && m.pick("style").equals("Circle")
                && two.save().equals(Crosshairs.preset("Circle Dot").save()) && clickText(ui, "Replace?")
                && two.save().equals(Crosshairs.preset("Circle").save()));
        check("clear asks first", clickText(ui, "Clear drawing") && !two.isEmpty() && clickText(ui, "Confirm?") && two.isEmpty());
        check("blank slot keeps vanilla", !(m.enabled = true) || !new CrosshairArt(nx).replacesVanilla());

        // Painting: find the grid from its title (grid starts 16 units below it, centred in a 210 wide card).
        var title = frame(ui).find("Draw your crosshair");
        float cell = 11, gx = title.x() - 10 + (210 - cell * 15) / 2, gy = title.y() + 16;
        ui.mouseDown(gx + cell * 2.5f, gy + cell * 3.5f, 0);
        ui.mouseUp();
        check("paint with mirror", two.get(2, 3) && two.get(12, 3) && two.get(2, 11) && two.get(12, 11));
        ui.mouseDown(gx + cell * 2.5f, gy + cell * 3.5f, 1);
        ui.mouseUp();
        check("right click erases", two.isEmpty());
        check("mirror switch label", frame(ui).find("Mirror drawing") != null);
        var mirror = frame(ui).find("Mirror drawing");
        CoreTest.click(ui, mirror.x() - 10 + 210 - 21, mirror.y() + 3);
        frame(ui);
        ui.mouseDown(gx + cell * 1.5f, gy + cell * 7.5f, 0);
        ui.mouseDrag(gx + cell * 9.5f, gy + cell * 7.5f);
        ui.mouseUp();
        boolean line = true;
        for (int x = 1; x <= 9; x++) line &= two.get(x, 7);
        check("drag draws a gapless line", line && !two.get(13, 7) && !two.get(10, 7));

        nx.config.flush();
        art = new CrosshairArt(nx);
        CoreTest.Rec drawn = new CoreTest.Rec(); art.render(drawn, 760, 460);
        check("custom crosshair draws", drawn.rects > 0 && art.replacesVanilla());
        Path dir = Files.createTempDirectory("nexora-xhair");
        Nexora a = new Nexora(fake, dir, s -> { });
        ((Setting.Pixels) a.modules.get("crosshair").setting("custom3")).set(4, 5, true);
        a.config.flush();
        Nexora reloaded = new Nexora(fake, dir, s -> { });
        check("drawing persists", ((Setting.Pixels) reloaded.modules.get("crosshair").setting("custom3")).get(4, 5));
        check("drawing not searchable", Search.find(nx.modules, "custom 1", 5).isEmpty());
        fake.cooldown = false;
        check("cooldown bar hidden without cooldown", frame(ui).find("Attack cooldown bar") == null);
        fake.cooldown = true;
        m.reset();
    }
}
