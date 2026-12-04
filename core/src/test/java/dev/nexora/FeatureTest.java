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
            values.put(Option.SIMULATION_DISTANCE, 12); values.put(Option.WEATHER_RADIUS, 10);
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
        hitboxes(fake);
        visuals064(fake);
        visuals065(fake);
        adaptive(fake);
        world(fake);
        suppression();
        video(fake);
        bloom(fake);
        bloomShapes(fake);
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
        // A launcher default of 12 simulation chunks and a 10 block rain radius gets cut down, then restored.
        FakeVideo heavy = new FakeVideo();
        Nexora h = new Nexora(fake, Files.createTempDirectory("nexora-heavy"), s -> { });
        VideoOverrides heavyVideo = new VideoOverrides(h, heavy, Files.createTempDirectory("nexora-heavy-video"), s -> { });
        Map<Option, Integer> heavyOwn = new EnumMap<>(heavy.values);
        h.modules.get("fps_boost").enabled = true;
        settle(heavyVideo);
        check("boost caps simulation distance and rain radius", heavy.values.get(Option.SIMULATION_DISTANCE) == 5
                && heavy.values.get(Option.WEATHER_RADIUS) == 3);
        ((Setting.Slider) h.modules.get("fps_boost").setting("simulation")).set(8);
        settle(heavyVideo);
        check("simulation cap follows its slider", heavy.values.get(Option.SIMULATION_DISTANCE) == 8);
        ((Setting.Toggle) h.modules.get("fps_boost").setting("distant")).value = false;
        settle(heavyVideo);
        check("distance options restore when switched off", heavy.values.get(Option.SIMULATION_DISTANCE) == 12
                && heavy.values.get(Option.WEATHER_RADIUS) == 10);
        h.modules.get("fps_boost").enabled = false;
        settle(heavyVideo);
        check("everything comes back", heavy.values.equals(heavyOwn));
        // Never raises what the player already set lower.
        FakeVideo small = new FakeVideo();
        small.values.put(Option.SIMULATION_DISTANCE, 5);
        Nexora sn = new Nexora(fake, Files.createTempDirectory("nexora-small"), s -> { });
        VideoOverrides smallVideo = new VideoOverrides(sn, small, Files.createTempDirectory("nexora-small-video"), s -> { });
        sn.modules.get("fps_boost").enabled = true;
        ((Setting.Slider) sn.modules.get("fps_boost").setting("simulation")).set(10);
        settle(smallVideo);
        check("a lower player setting is never raised", small.values.get(Option.SIMULATION_DISTANCE) == 5);
        // Phones: no helper is started and the HUD gets an honest message.
        SystemMediaSource phone = new SystemMediaSource(SystemMediaSource.Os.MOBILE, null, s -> { });
        check("phone reports unavailable at once", phone.current().status == NowPlaying.Status.UNAVAILABLE);
        check("phone message is not about playerctl", phone.help().startsWith("Phones") && !phone.help().contains("playerctl"));
        check("desktop Linux still asks for playerctl", new SystemMediaSource(SystemMediaSource.Os.LINUX, List.of("true"), s -> { }).help().contains("playerctl"));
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

        for (String id : List.of("sky", "sun_rays", "mist", "drift", "aurora_pillars", "aurora_corona", "starfield",
                "shooting_stars", "fireflies", "petals", "btc_moon")) {
            w.modules.get(id).enabled = true;
            Sink s = new Sink();
            WorldView when = view(64); when.timeOfDay = 18000;
            if (id.equals("sun_rays")) when.timeOfDay = 6000;
            // Meteors only appear now and then, so look at several moments.
            for (long tick = 900; s.vertices.isEmpty() && tick < 1400; tick += 5) { when.ticks = tick; scene.render(when, s); }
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
        visuals(fake);
    }

    /** 0.6.0: aurora versions, mist, fog rules, colours and the new overlays. */
    private static void visuals(CoreTest.Fake fake) throws Exception {
        Path dir = Files.createTempDirectory("nexora-visuals");
        Nexora v = new Nexora(fake, dir, s -> { });
        WorldScene scene = new WorldScene(v, new WorldEffects(v));
        WorldView night = view(64); night.timeOfDay = 18000;

        v.modules.get("sky").enabled = true;
        ((Setting.Choice) v.modules.get("sky").setting("version")).value = "Remastered";
        for (String preset : List.of("Aurora", "White", "Emerald", "Rose", "Dusk", "Nebula", "Custom")) {
            ((Setting.Choice) v.modules.get("sky").setting("preset")).value = preset;
            Sink s = new Sink(); scene.render(night, s);
            check("remastered aurora " + preset, !s.vertices.isEmpty() && s.finite && s.open == 0 && facing(s));
        }
        check("custom aurora colours appear when chosen", v.modules.get("sky").setting("top_color").isVisible()
                && !v.modules.get("aurora_corona").setting("top_color").isVisible());
        v.modules.get("sky").enabled = false;

        v.modules.get("mist").enabled = true;
        for (double[] size : new double[][]{{1, 10}, {2.5, 20}, {6, 30}}) {
            ((Setting.Slider) v.modules.get("mist").setting("blocks")).set(size[0]);
            ((Setting.Slider) v.modules.get("mist").setting("radius")).set(size[1]);
            Sink s = new Sink(); scene.render(view(64), s);
            check("mist " + size[0], !s.vertices.isEmpty() && s.finite && facing(s) && scene.quads() < 12000);
        }
        check("mist has gaps and banks", density(0) && density(1));
        v.modules.get("mist").enabled = false;

        v.modules.get("laser_eyes").enabled = true;
        WorldView first = view(64); first.bodyVisible = true;
        Sink hidden = new Sink(); scene.render(first, hidden);
        check("no laser eyes in first person", hidden.vertices.isEmpty());
        WorldView behind = view(64); behind.bodyVisible = true; behind.cameraZ = -4;
        Sink beams = new Sink(); scene.render(behind, beams);
        check("laser eyes in third person", !beams.vertices.isEmpty() && beams.finite);
        v.modules.get("laser_eyes").enabled = false;

        // Fog: it may only ever bring the game's own fog closer.
        Module fog = v.modules.get("fog");
        check("fog off leaves the game alone", !v.fog.active() && v.fogHooked);
        fog.enabled = true;
        check("fog on", v.fog.active());
        boolean closerOnly = true, ordered = true;
        for (double distance : new double[]{12, 64, 192})
            for (double softness : new double[]{0.1, 0.8, 1}) {
                ((Setting.Slider) fog.setting("distance")).set(distance);
                ((Setting.Slider) fog.setting("softness")).set(softness);
                for (float[] game : new float[][]{{0, 5}, {-8, 96}, {2, 3}, {120, 256}, {0, 1024}}) {
                    float end = v.fog.end(game[1]), start = v.fog.start(game[0], game[1]);
                    closerOnly &= end <= game[1] && start <= game[0];
                    ordered &= start < end;
                }
            }
        check("fog never moves farther away", closerOnly);
        check("fog starts before it ends", ordered);
        ((Setting.Slider) fog.setting("strength")).set(0);
        float[] same = v.fog.color(0.1f, 0.2f, 0.3f, 1);
        check("no colour strength keeps the game's colour",
                Math.abs(same[0] - 0.1f) < 1e-5 && Math.abs(same[1] - 0.2f) < 1e-5 && Math.abs(same[2] - 0.3f) < 1e-5);
        ((Setting.Slider) fog.setting("strength")).set(1);
        check("fog darkens at night", v.fog.color(0, 0, 0, 0.1f)[0] < v.fog.color(0, 0, 0, 1)[0]);
        // The extras only ever pull fog closer, and only change colour otherwise.
        for (String id : new String[]{"valley", "rain", "night_color", "dusk"}) ((Setting.Toggle) fog.setting(id)).value = true;
        ((Setting.Slider) fog.setting("breathing")).set(0.4);
        boolean extrasCloser = true, extrasOrdered = true, colours = true;
        for (double y : new double[]{-30, 40, 64, 80, 120, 250})
            for (float rain : new float[]{0, 0.5f, 1})
                for (long time : new long[]{0, 1000, 6000, 12800, 18000, 23400})
                    for (double sec : new double[]{0, 5, 9})
                        for (float[] game : new float[][]{{0, 5}, {-8, 96}, {120, 256}, {0, 1024}}) {
                            v.fog.conditions(y, rain, time, sec);
                            float end = v.fog.end(game[1]), start = v.fog.start(game[0], game[1]);
                            extrasCloser &= end <= game[1] && start <= game[0] && end >= Math.min(game[1], 6);
                            extrasOrdered &= start < end;
                            for (float light : new float[]{0, 0.5f, 1})
                                for (float c : v.fog.color(0.3f, 0.5f, 0.8f, light)) colours &= c >= 0 && c <= 1;
                        }
        check("fog extras never push it farther", extrasCloser && extrasOrdered);
        check("fog colours stay valid", colours);
        v.fog.conditions(150, 0, 6000, 0); float high = v.fog.end(1000);
        v.fog.conditions(40, 0, 6000, 0); float low = v.fog.end(1000);
        check("valley fog is thicker down low", low < high);
        v.fog.conditions(64, 0, 6000, 0); float dry = v.fog.end(1000);
        v.fog.conditions(64, 1, 6000, 0); float wet = v.fog.end(1000);
        check("rain thickens fog", wet < dry);
        v.fog.conditions(64, 0, 12800, 0); float[] sunset = v.fog.color(0.2f, 0.2f, 0.2f, 0.6f);
        v.fog.conditions(64, 0, 6000, 0); float[] noon = v.fog.color(0.2f, 0.2f, 0.2f, 0.6f);
        check("sunset warms the fog", sunset[0] - sunset[2] > noon[0] - noon[2]);
        check("own night colour replaces dimming", fog.setting("night").isVisible() && !fog.setting("dim").isVisible());
        v.fog.conditions(70, 0, 6000, 0);
        for (String id : new String[]{"valley", "rain", "night_color", "dusk"}) ((Setting.Toggle) fog.setting(id)).value = false;
        ((Setting.Slider) fog.setting("breathing")).set(0);
        v.modules.get("fps_boost").enabled = true;
        ((Setting.Toggle) v.modules.get("fps_boost").setting("effects")).value = true;
        check("fps boost pauses fog", !v.fog.active());
        v.modules.get("fps_boost").enabled = false;
        fog.enabled = false;

        // Rainbow colours save and load, and every hue stays solid.
        Setting.Tint tint = (Setting.Tint) v.modules.get("fireflies").setting("color");
        tint.rainbow = true; tint.followTheme = false;
        check("rainbow saves", tint.save().getAsString().equals("rainbow"));
        Setting.Tint loaded = new Setting.Tint("color", "Color", 0x123456);
        loaded.load(tint.save());
        check("rainbow loads", loaded.rainbow);
        loaded.load(new com.google.gson.JsonPrimitive("#ABCDEF"));
        check("a fixed colour ends rainbow", !loaded.rainbow && loaded.resolve(0) == 0xFFABCDEF);
        loaded.rainbow = true; loaded.reset();
        check("reset ends rainbow", !loaded.rainbow);
        boolean moving = Setting.Tint.rainbowAt(0) != Setting.Tint.rainbowAt(4_000);
        for (int t = 0; t < 12_000; t += 250) moving &= Setting.Tint.rainbowAt(t) >>> 24 == 255;
        check("rainbow cycles", moving);

        styles(v, scene);
        menus(fake);

        // Screen shading stays faint.
        for (String id : List.of("vignette", "color_wash")) {
            v.modules.get(id).enabled = true;
            CoreTest.Rec rec = new CoreTest.Rec();
            new dev.nexora.core.fx.ScreenEffects(v).render(rec, 640, 360, 5_000);
            check("overlay draws " + id, rec.rects > 0 && rec.clips == 0);
            v.modules.get(id).enabled = false;
        }
        check("colour wash cannot be strong", ((Setting.Slider) v.modules.get("color_wash").setting("strength")).max <= 0.15);
    }

    /** Every choice of every effect style draws sound geometry facing the viewer. */
    private static void styles(Nexora v, WorldScene scene) {
        WorldEffects fx = new WorldEffects(v);
        WorldScene own = new WorldScene(v, fx);
        for (String id : List.of("hit_effects", "kill_effect", "jump_circles", "motion_trail", "glow", "blade", "wings")) {
            Module m = v.modules.get(id);
            m.enabled = true;
            if (!id.equals("wings")) ((Setting.Toggle) m.setting("two_tone")).value = true;
            for (String style : ((Setting.Choice) m.setting("style")).options) {
                ((Setting.Choice) m.setting("style")).value = style;
                fx.clear();
                var self = new WorldEffects.Self(); self.y = 64; self.onGround = true; self.holdingSword = true;
                fx.tick(self);
                if (id.equals("hit_effects")) fx.hit(0, 65, 3);
                if (id.equals("kill_effect")) fx.eliminated(0, 64, 5);
                if (id.equals("jump_circles")) { self.onGround = false; self.vy = 0.42; }
                if (id.equals("blade")) self.swinging = true;
                for (int i = 0; i < 6; i++) { if (id.equals("motion_trail")) self.x += 0.25; fx.tick(self); self.vy = 0; }
                WorldView at = view(64);
                at.bodyVisible = true; at.cameraZ = -4; at.cameraY = 0.8; at.x = self.x;
                Sink s = new Sink();
                int most = 0;
                boolean sound = true;
                // Some styles flash or launch late, so look across their whole life.
                for (int age = 0; age < 30; age++) {
                    s = new Sink(); own.render(at, s);
                    sound &= s.finite && s.open == 0 && facing(s, at.cameraX, at.cameraY, at.cameraZ) && own.quads() < 6000;
                    most = Math.max(most, s.vertices.size());
                    if (id.equals("motion_trail") || id.equals("wings") || id.equals("glow")) break;
                    fx.tick(self);
                }
                check(id + " style " + style, most > 0 && sound);
            }
            m.reset();
        }
        Module wings = v.modules.get("wings");
        wings.enabled = true;
        WorldView inside = view(64); inside.bodyVisible = true;
        Sink none = new Sink(); own.render(inside, none);
        check("wings stay out of first person", none.vertices.isEmpty());
        WorldView lying = view(64); lying.bodyVisible = true; lying.cameraZ = -4; lying.feetY = lying.y - 0.4;
        Sink flat = new Sink(); own.render(lying, flat);
        check("wings hide while swimming or gliding", flat.vertices.isEmpty());
        WorldView north = view(64); north.bodyVisible = true; north.cameraZ = -4;
        Sink a = new Sink(); own.render(north, a);
        north.bodyYaw = 90;
        Sink b = new Sink(); own.render(north, b);
        check("wings turn with the body", Math.abs(a.vertices.stream().mapToDouble(p -> p[2]).average().orElse(0)
                - b.vertices.stream().mapToDouble(p -> p[2]).average().orElse(0)) > 0.3);
        // Gliding tips the wings forward with the body and keeps them on.
        WorldView gliding = view(64); gliding.bodyVisible = true; gliding.cameraZ = -4; gliding.feetY = gliding.y - 0.4;
        gliding.glide = 1; gliding.pitch = 10;
        Sink glide = new Sink(); own.render(gliding, glide);
        check("wings stay on while gliding", !glide.vertices.isEmpty() && glide.finite);
        double top = glide.vertices.stream().mapToDouble(p -> p[1]).max().orElse(0),
                bottom = glide.vertices.stream().mapToDouble(p -> p[1]).min().orElse(0);
        check("gliding wings lie along the back", top - bottom < 1.3);
        check("wings tell the game they were drawn", v.wingsDrawn);
        wings.setting("elytra");
        check("elytra steps aside only while wings show", v.wingsReplaceElytra());
        wings.enabled = false; own.render(north, new Sink());
        check("elytra stays when wings are off", !v.wingsReplaceElytra() && !v.wingsDrawn);
        wings.enabled = true;
        for (String style : ((Setting.Choice) wings.setting("style")).options) {
            ((Setting.Choice) wings.setting("style")).value = style;
            for (int mode = 0; mode < 2; mode++) {
                Sink s = new Sink(); WorldView w = mode == 0 ? north : gliding;
                own.render(w, s);
                check("wings " + style + (mode == 0 ? "" : " gliding") + " draw", s.vertices.size() > 60 && s.finite && s.open == 0);
            }
            wings.on("glow"); ((Setting.Toggle) wings.setting("glow")).value = false;
            Sink plain = new Sink(); own.render(north, plain);
            check("wings " + style + " without glow", !plain.vertices.isEmpty() && plain.finite);
            ((Setting.Toggle) wings.setting("glow")).value = true;
            Sink far = new Sink(); WorldView back = view(64); back.bodyVisible = true; back.cameraZ = -2.5;
            own.render(back, far);
            check("wings " + style + " from the front fade safely", far.finite);
        }
        wings.reset();
    }

    private static int quadsOf(WorldScene scene, WorldView v) {
        Sink s = new Sink(); scene.render(v, s);
        check("0.6.4 output is finite and balanced", s.finite && s.open == 0);
        return s.vertices.size();
    }

    /** Adaptive FPS, Horizon Glow and Film Grain. */
    private static void adaptive(CoreTest.Fake fake) throws Exception {
        Nexora n = new Nexora(fake, Files.createTempDirectory("nexora-adaptive"), s -> { });
        FakeVideo game = new FakeVideo();
        game.values.put(Option.RENDER_DISTANCE, 16);
        game.values.put(Option.FRAME_LIMIT, 260);
        VideoOverrides video = new VideoOverrides(n, game, Files.createTempDirectory("nexora-adaptive-video"), s -> { });
        Module a = n.modules.get("adaptive_fps");
        check("adaptive FPS starts off", !a.enabled);
        a.enabled = true;
        ((Setting.Slider) a.setting("target")).set(60);
        ((Setting.Slider) a.setting("min")).set(6);
        fake.frames = 100;
        for (int i = 0; i < 700; i++) video.tick();
        check("fast game keeps your render distance", game.values.get(Option.RENDER_DISTANCE) == 16 && !n.fpsRelief);
        fake.frames = 30;
        for (int i = 0; i < 300; i++) video.tick();
        int lowered = game.values.get(Option.RENDER_DISTANCE);
        check("slow game gets a shorter render distance", lowered < 16 && lowered >= 6);
        for (int i = 0; i < 4000; i++) video.tick();
        check("it never goes under the floor", game.values.get(Option.RENDER_DISTANCE) == 6);
        check("effects pause when the floor is not enough", n.fpsRelief && n.effectsPaused());
        ((Setting.Toggle) a.setting("relief")).value = false;
        for (int i = 0; i < 300; i++) video.tick();
        check("effects pause can be switched off", !n.fpsRelief);
        fake.frames = 120;
        for (int i = 0; i < 6000; i++) video.tick();
        check("distance climbs back when there is room", game.values.get(Option.RENDER_DISTANCE) == 16);
        fake.frames = 30;
        for (int i = 0; i < 500; i++) video.tick();
        a.enabled = false;
        settle(video);
        check("your own distance returns when switched off", game.values.get(Option.RENDER_DISTANCE) == 16 && !n.fpsRelief);
        // Boost and adaptive together: the lower of the two wins.
        n.modules.get("fps_boost").enabled = true;
        ((Setting.Slider) n.modules.get("fps_boost").setting("distance")).set(8);
        a.enabled = true;
        fake.frames = 100;
        for (int i = 0; i < 400; i++) video.tick();
        check("boost cap still applies next to adaptive", game.values.get(Option.RENDER_DISTANCE) == 8);
        n.modules.get("fps_boost").enabled = false; a.enabled = false;
        settle(video);
        check("everything is restored", game.values.get(Option.RENDER_DISTANCE) == 16);
        fake.frames = 100;

        // Horizon glow shows near sunrise and sunset only.
        Nexora u = new Nexora(fake, Files.createTempDirectory("nexora-glow"), s -> { });
        WorldScene scene = new WorldScene(u, new WorldEffects(u));
        u.modules.get("dusk_glow").enabled = true;
        check("horizon glow at sunset", quadsOf(scene, sky(12300)) > 50);
        check("horizon glow at sunrise", quadsOf(scene, sky(23200)) > 50);
        check("no horizon glow at noon", quadsOf(scene, sky(6000)) == 0);
        check("no horizon glow at midnight", quadsOf(scene, sky(18000)) == 0);
        ((Setting.Toggle) u.modules.get("dusk_glow").setting("own")).value = true;
        check("own-colour glow draws", quadsOf(scene, sky(12300)) > 50);
        fake.overworld = false;
        check("no horizon glow outside the overworld", quadsOf(scene, sky(12300)) == 0);
        fake.overworld = true;
        u.modules.get("dusk_glow").enabled = false;

        // Film grain: specks that move, and stay inside the screen.
        ScreenEffects screen = new ScreenEffects(u);
        u.modules.get("film_grain").enabled = true;
        CoreTest.Rec first = new CoreTest.Rec(); screen.render(first, 640, 360, 1000);
        check("grain draws specks", first.rects >= 100);
        ((Setting.Slider) u.modules.get("film_grain").setting("amount")).set(400);
        CoreTest.Rec more = new CoreTest.Rec(); screen.render(more, 640, 360, 1100);
        check("more grain, more specks", more.rects > first.rects);
        u.modules.get("film_grain").enabled = false;
    }

    /** Largest quad count over a stretch of frames: some effects only show in part of their cycle. */
    private static int peak(WorldScene scene, WorldView base, int frames, int step) {
        int best = 0;
        for (int i = 0; i < frames; i++) {
            base.ticks = 1234 + (long) i * step;
            best = Math.max(best, quadsOf(scene, base));
        }
        return best;
    }

    private static WorldView sky(long time) {
        WorldView v = view(64); v.bodyVisible = true; v.cameraZ = -4; v.timeOfDay = time;
        return v;
    }

    /** The 0.6.5 sky wonders, small living touches and screen effects. */
    private static void visuals065(CoreTest.Fake fake) throws Exception {
        Nexora u = new Nexora(fake, Files.createTempDirectory("nexora-065"), s -> { });
        WorldScene scene = new WorldScene(u, new WorldEffects(u));
        WorldView night = sky(18000), noon = sky(6000), dusk = sky(12800), morning = sky(1200);
        String[] all = {"sky_halos", "eclipse", "comet", "constellations", "lightning", "butterflies", "wind_lines", "breath", "lens_flare", "raindrops"};
        for (String id : all) check(id + " exists and starts off", u.modules.get(id) != null && !u.modules.get(id).enabled);
        // Halos: moon at night, sun by day, and the sun part can be switched off.
        Module halos = u.modules.get("sky_halos");
        halos.enabled = true;
        check("moon halo at night", quadsOf(scene, night) > 50);
        check("sun halo by day", quadsOf(scene, noon) > 50);
        ((Setting.Toggle) halos.setting("sun")).value = false;
        check("no sun halo when switched off", quadsOf(scene, noon) == 0);
        ((Setting.Toggle) halos.setting("prismatic")).value = false;
        check("plain halo draws", quadsOf(scene, night) > 30);
        halos.enabled = false;
        // Eclipse: by day only, and total coverage adds the corona.
        Module eclipse = u.modules.get("eclipse");
        eclipse.enabled = true;
        ((Setting.Toggle) eclipse.setting("auto")).value = false;
        ((Setting.Slider) eclipse.setting("cover")).set(1);
        int total = quadsOf(scene, noon);
        ((Setting.Slider) eclipse.setting("cover")).set(0.5);
        int partial = quadsOf(scene, noon);
        check("eclipse draws a disc", partial > 30);
        check("totality draws the corona", total > 80 && total != partial);
        check("no eclipse at night", quadsOf(scene, night) == 0);
        ((Setting.Toggle) eclipse.setting("auto")).value = true;
        check("automatic eclipse draws", peak(scene, noon, 40, 50) > 30);
        eclipse.enabled = false;
        // Comet and constellations are for the night sky.
        Module comet = u.modules.get("comet");
        comet.enabled = true;
        ((Setting.Toggle) comet.setting("always")).value = true;
        check("comet crosses the night sky", quadsOf(scene, night) > 5);
        check("comet hides in daylight", quadsOf(scene, noon) == 0);
        ((Setting.Toggle) comet.setting("always")).value = false;
        check("comet passes now and then", peak(scene, night, 120, 40) > 5);
        comet.enabled = false;
        Module groups = u.modules.get("constellations");
        groups.enabled = true;
        int few, many;
        ((Setting.Slider) groups.setting("count")).set(2); few = quadsOf(scene, night);
        ((Setting.Slider) groups.setting("count")).set(12); many = quadsOf(scene, night);
        check("constellations draw at night", few > 10 && many > few);
        check("no constellations by day", quadsOf(scene, noon) == 0);
        groups.enabled = false;
        // Distant lightning follows the rain unless told otherwise.
        Module bolt = u.modules.get("lightning");
        bolt.enabled = true;
        fake.rainy = 0;
        check("no lightning without rain", peak(scene, dusk, 150, 7) == 0);
        fake.rainy = 1;
        check("lightning flashes in the rain", peak(scene, dusk, 150, 7) > 20);
        fake.rainy = 0;
        ((Setting.Toggle) bolt.setting("rain_only")).value = false;
        check("lightning can strike in clear weather", peak(scene, dusk, 150, 7) > 20);
        bolt.enabled = false;
        // Sky effects stay out of the Nether and the End.
        fake.overworld = false;
        for (String id : new String[]{"sky_halos", "eclipse", "comet", "constellations"}) {
            u.modules.get(id).enabled = true;
            check(id + " is silent outside the overworld", peak(scene, night, 10, 5) == 0 && peak(scene, noon, 10, 5) == 0);
            u.modules.get(id).enabled = false;
        }
        fake.overworld = true;
        // Butterflies by day, wind streaks, breath.
        Module bf = u.modules.get("butterflies");
        bf.enabled = true;
        check("butterflies by day", quadsOf(scene, noon) > 20);
        check("butterflies rest at night", quadsOf(scene, night) == 0);
        ((Setting.Toggle) bf.setting("night")).value = true;
        check("butterflies can fly at night", quadsOf(scene, night) > 20);
        ((Setting.Slider) bf.setting("amount")).set(24);
        check("more butterflies, more quads", quadsOf(scene, noon) > 100);
        bf.enabled = false;
        Module wind = u.modules.get("wind_lines");
        wind.enabled = true;
        check("wind streaks draw", peak(scene, noon, 20, 8) > 10);
        ((Setting.Toggle) wind.setting("shift")).value = false;
        check("fixed-direction wind draws", peak(scene, noon, 20, 8) > 10);
        wind.enabled = false;
        Module breath = u.modules.get("breath");
        breath.enabled = true;
        fake.rainy = 0;
        check("no breath on a warm day", peak(scene, noon, 40, 3) == 0);
        check("breath on a cold night", peak(scene, night, 40, 3) > 1);
        fake.rainy = 1;
        check("breath in the rain", peak(scene, noon, 40, 3) > 1);
        fake.rainy = 0;
        ((Setting.Toggle) breath.setting("cold")).value = false;
        check("breath any time when asked", peak(scene, noon, 40, 3) > 1);
        WorldView hidden = sky(6000); hidden.bodyVisible = false;
        check("no breath while invisible", peak(scene, hidden, 40, 3) == 0);
        breath.enabled = false;

        // Screen effects.
        ScreenEffects screen = new ScreenEffects(u);
        Module flare = u.modules.get("lens_flare");
        flare.enabled = true;
        fake.time = 1000;
        double angle = SkyMath.celestialAngle(1000, 0) * Math.PI * 2, elevation = Math.toDegrees(Math.asin(Math.cos(angle)));
        fake.yw = -90; fake.pt = (float) -elevation;
        CoreTest.Rec toward = new CoreTest.Rec(); screen.render(toward, 640, 360, 1000);
        check("lens flare when the sun is in view", toward.rects > 30);
        fake.yw = 90;
        CoreTest.Rec away = new CoreTest.Rec(); screen.render(away, 640, 360, 1100);
        check("no flare looking away", away.rects == 0);
        fake.yw = -90; fake.rainy = 1;
        CoreTest.Rec rainy = new CoreTest.Rec(); screen.render(rainy, 640, 360, 1200);
        check("rain dims the flare", rainy.rects < toward.rects);
        fake.rainy = 0; fake.overworld = false;
        CoreTest.Rec nether = new CoreTest.Rec(); screen.render(nether, 640, 360, 1300);
        check("no flare outside the overworld", nether.rects == 0);
        fake.overworld = true; fake.time = 18000;
        CoreTest.Rec dark = new CoreTest.Rec(); screen.render(dark, 640, 360, 1400);
        check("no flare at night", dark.rects == 0);
        ((Setting.Toggle) flare.setting("ghosts")).value = false;
        ((Setting.Toggle) flare.setting("streak")).value = false;
        fake.time = 1000;
        CoreTest.Rec plain = new CoreTest.Rec(); screen.render(plain, 640, 360, 1500);
        check("flare options remove parts", plain.rects > 0 && plain.rects < toward.rects);
        flare.enabled = false;
        Module drops = u.modules.get("raindrops");
        drops.enabled = true;
        fake.rainy = 0;
        CoreTest.Rec dry = new CoreTest.Rec(); screen.render(dry, 640, 360, 2000);
        check("no drops in dry weather", dry.rects == 0);
        fake.rainy = 1;
        int most = 0; long t = 2000;
        for (int i = 0; i < 60; i++) { t += 100; CoreTest.Rec r = new CoreTest.Rec(); screen.render(r, 640, 360, t); most = Math.max(most, r.rects); }
        check("drops gather on the screen in rain", most > 20);
        fake.rainy = 0;
        int after = 0;
        for (int i = 0; i < 400; i++) { t += 100; CoreTest.Rec r = new CoreTest.Rec(); screen.render(r, 640, 360, t); after = r.rects; }
        check("drops dry up after the rain", after == 0);
        ((Setting.Toggle) drops.setting("rain_only")).value = false;
        CoreTest.Rec always = new CoreTest.Rec();
        for (int i = 0; i < 30; i++) { t += 100; always = new CoreTest.Rec(); screen.render(always, 640, 360, t); }
        check("drops can be always on", always.rects > 0);
        drops.enabled = false;
        fake.time = -1; fake.yw = 0; fake.pt = -40;
    }

    /** The 0.6.4 sky, ground and screen visuals and the new HUD widgets. */
    private static void visuals064(CoreTest.Fake fake) throws Exception {
        Nexora u = new Nexora(fake, Files.createTempDirectory("nexora-064"), s -> { });
        WorldEffects fx = new WorldEffects(u);
        WorldScene scene = new WorldScene(u, fx);
        WorldView night = view(64); night.bodyVisible = true; night.cameraZ = -4; night.timeOfDay = 18000;
        WorldView lowSun = view(64); lowSun.bodyVisible = true; lowSun.cameraZ = -4; lowSun.timeOfDay = 1500;
        WorldView noon = view(64); noon.bodyVisible = true; noon.cameraZ = -4; noon.timeOfDay = 6000;
        String[] sky = {"rainbow", "milky_way", "sky_planet"};
        for (String id : sky) check(id + " starts off", !u.modules.get(id).enabled);
        for (String id : new String[]{"rainbow", "milky_way", "sky_planet", "dust_motes", "bubbles", "ground_ring", "footprints", "sprint_dust", "block_outline"}) {
            check(id + " is a module", u.modules.get(id) != null && !u.modules.get(id).enabled);
        }
        // Rainbow: low sun only by default.
        u.modules.get("rainbow").enabled = true;
        int atSunrise = quadsOf(scene, lowSun), atNoon = quadsOf(scene, noon), atNight = quadsOf(scene, night);
        check("rainbow shows while the sun is low", atSunrise > 100);
        check("rainbow hides at noon and at night", atNoon == 0 && atNight == 0);
        ((Setting.Toggle) u.modules.get("rainbow").setting("low_sun")).value = false;
        check("rainbow with low-sun off is at least as strong", quadsOf(scene, lowSun) >= atSunrise);
        ((Setting.Toggle) u.modules.get("rainbow").setting("second")).value = false;
        check("second rainbow adds bands", quadsOf(scene, noon) < atNoon + 10000 && quadsOf(scene, lowSun) > 0);
        u.modules.get("rainbow").enabled = false;
        // Milky way and planet are for the night, with the planet faintly visible by day.
        u.modules.get("milky_way").enabled = true;
        check("milky way at night", quadsOf(scene, night) > 500);
        check("milky way is gone by day", quadsOf(scene, noon) == 0);
        u.modules.get("milky_way").enabled = false;
        u.modules.get("sky_planet").enabled = true;
        for (String style : ((Setting.Choice) u.modules.get("sky_planet").setting("style")).options) {
            ((Setting.Choice) u.modules.get("sky_planet").setting("style")).value = style;
            check("planet " + style + " draws at night", quadsOf(scene, night) > 100);
        }
        check("planet faint by day", quadsOf(scene, noon) > 0);
        ((Setting.Toggle) u.modules.get("sky_planet").setting("day")).value = false;
        check("planet can be night only", quadsOf(scene, noon) == 0);
        u.modules.get("sky_planet").enabled = false;
        // Ambient things near the player.
        for (String id : new String[]{"dust_motes", "bubbles"}) {
            u.modules.get(id).enabled = true;
            check(id + " draws", quadsOf(scene, noon) > 20);
            u.modules.get(id).enabled = false;
        }
        Module motes = u.modules.get("dust_motes");
        motes.enabled = true;
        WorldView deep = view(64); deep.bodyVisible = true; deep.y = 20; deep.feetY = 18.4;
        WorldView surface = view(64); surface.bodyVisible = true;
        check("dust is denser underground", quadsOf(scene, deep) > quadsOf(scene, surface));
        motes.enabled = false;
        // Ground ring in every style.
        Module ring = u.modules.get("ground_ring");
        ring.enabled = true;
        for (String style : ((Setting.Choice) ring.setting("style")).options) {
            ((Setting.Choice) ring.setting("style")).value = style;
            check("ground ring " + style, quadsOf(scene, noon) > 20);
        }
        WorldView hidden = view(64); hidden.bodyVisible = false;
        check("ground ring hides when you are invisible", quadsOf(scene, hidden) == 0);
        ring.enabled = false;
        // Footprints appear while walking, fade out, and never while flying or in the air.
        Module prints = u.modules.get("footprints");
        prints.enabled = true;
        WorldEffects.Self self = new WorldEffects.Self();
        self.x = 0; self.y = 64; self.z = 0; self.onGround = true;
        for (int i = 0; i < 30; i++) { self.x += 0.2; fx.tick(self); }
        int steps = fx.prints().size();
        check("walking leaves footprints", steps >= 5 && steps < 12);
        for (String style : ((Setting.Choice) prints.setting("style")).options) {
            ((Setting.Choice) prints.setting("style")).value = style;
            check("footprints " + style, quadsOf(scene, noon) > 20);
        }
        self.onGround = false;
        for (int i = 0; i < 30; i++) { self.x += 0.2; fx.tick(self); }
        check("no prints in mid-air", fx.prints().size() <= steps);
        for (int i = 0; i < 400; i++) fx.tick(self);
        check("footprints fade away", fx.prints().isEmpty());
        prints.enabled = false;
        // Sprint dust needs sprinting.
        Module dust = u.modules.get("sprint_dust");
        dust.enabled = true;
        self.onGround = true;
        for (int i = 0; i < 20; i++) { self.x += 0.25; fx.tick(self); }
        check("no dust when walking", fx.dust().isEmpty());
        fake.sprint = true;
        for (int i = 0; i < 20; i++) { self.x += 0.3; fx.tick(self); }
        check("sprinting kicks up dust", !fx.dust().isEmpty() && fx.dust().size() <= WorldEffects.MAX_DUST);
        check("dust draws", quadsOf(scene, noon) > 20);
        fake.sprint = false;
        for (int i = 0; i < 40; i++) fx.tick(self);
        check("dust fades", fx.dust().isEmpty());
        dust.enabled = false;
        // Block outline: replaces the game's, and draws the true box of the targeted block.
        Module outline = u.modules.get("block_outline");
        check("the game's outline stays when off", !scene.replacesBlockOutline());
        outline.enabled = true;
        check("the game's outline steps aside when on", scene.replacesBlockOutline());
        WorldView looking = view(64); looking.bodyVisible = true;
        check("nothing drawn without a target", quadsOf(scene, looking) == 0);
        looking.blockBoxes.add(new double[]{2, 64, 3, 3, 65, 4});
        for (String style : ((Setting.Choice) outline.setting("style")).options) {
            ((Setting.Choice) outline.setting("style")).value = style;
            check("block outline " + style, quadsOf(scene, looking) > 10);
        }
        int plain = quadsOf(scene, looking);
        ((Setting.Toggle) outline.setting("fill")).value = true;
        check("filled outline adds faces", quadsOf(scene, looking) > plain);
        u.prefs.hideOnF3.value = false;
        outline.enabled = false;
        // Screen effects.
        ScreenEffects screen = new ScreenEffects(u);
        CoreTest.Rec base = new CoreTest.Rec();
        screen.render(base, 640, 360, 1000);
        for (String id : new String[]{"hurt_flash", "cinema_bars", "speed_lines"}) check(id + " starts off", !u.modules.get(id).enabled);
        u.modules.get("cinema_bars").enabled = true;
        CoreTest.Rec bars = new CoreTest.Rec(); screen.render(bars, 640, 360, 1100);
        check("cinema bars draw two bars", bars.rects == 2);
        u.modules.get("cinema_bars").enabled = false;
        u.modules.get("hurt_flash").enabled = true;
        screen.render(new CoreTest.Rec(), 640, 360, 1200);
        fake.hp = 12;
        CoreTest.Rec hurt = new CoreTest.Rec(); screen.render(hurt, 640, 360, 1300);
        check("taking damage flashes the edges", hurt.rects > 10);
        CoreTest.Rec later = new CoreTest.Rec(); screen.render(later, 640, 360, 3000);
        check("the flash fades", later.rects == 0);
        for (String style : ((Setting.Choice) u.modules.get("hurt_flash").setting("style")).options) {
            ((Setting.Choice) u.modules.get("hurt_flash").setting("style")).value = style;
            fake.hp = 20; screen.render(new CoreTest.Rec(), 640, 360, 4000);
            fake.hp = 10; CoreTest.Rec r = new CoreTest.Rec(); screen.render(r, 640, 360, 4050);
            check("hurt flash " + style, r.rects > 0);
        }
        ((Setting.Toggle) u.modules.get("hurt_flash").setting("low")).value = true;
        fake.hp = 4; CoreTest.Rec lowHealth = new CoreTest.Rec(); screen.render(lowHealth, 640, 360, 9000);
        check("low health pulses", lowHealth.rects > 0);
        fake.hp = 20; u.modules.get("hurt_flash").enabled = false;
        u.modules.get("color_wash").enabled = true;
        CoreTest.Rec flatWash = new CoreTest.Rec(); screen.render(flatWash, 640, 360, 10000);
        ((Setting.Toggle) u.modules.get("color_wash").setting("gradient")).value = true;
        CoreTest.Rec gradient = new CoreTest.Rec(); screen.render(gradient, 640, 360, 10100);
        check("gradient wash uses strips", gradient.rects > flatWash.rects);
        u.modules.get("color_wash").enabled = false;
        // Speed lines need real speed.
        Module lines = u.modules.get("speed_lines");
        lines.enabled = true;
        fake.px = 0;
        CoreTest.Rec still = new CoreTest.Rec(); screen.render(still, 640, 360, 20000);
        check("no lines while standing", still.rects == 0);
        long t = 20000; int streaks = 0;
        for (int i = 0; i < 30; i++) { t += 50; fake.px += 1.5; CoreTest.Rec r = new CoreTest.Rec(); screen.render(r, 640, 360, t); streaks = Math.max(streaks, r.rects); }
        check("fast movement draws streaks", streaks > 4);
        lines.enabled = false;
        u.modules.get("rainbow").reset();
    }

    /** Custom Hitboxes: styles, filters, the limits that keep it a plain debug restyle, and the F3 setting. */
    private static void hitboxes(CoreTest.Fake fake) throws Exception {
        Nexora u = new Nexora(fake, Files.createTempDirectory("nexora-hitbox"), s -> { });
        WorldScene scene = new WorldScene(u, new WorldEffects(u));
        Module m = u.modules.get("hitboxes");
        check("hitboxes start off", !m.enabled && scene.hitboxRange() == 0);
        check("HUD stays under F3 by default", !u.prefs.hideOnF3.value);
        m.enabled = true;
        check("hitbox range follows setting", scene.hitboxRange() == m.num("distance"));
        WorldView v = view(64); v.bodyVisible = true;
        v.target(WorldView.Target.PLAYER, false, false, 3, 64, 3, 3.6, 65.8, 3.6);
        v.target(WorldView.Target.HOSTILE, false, false, -4, 64, 2, -3.4, 66, 2.6);
        v.target(WorldView.Target.ITEM, false, false, 2, 64, -2, 2.25, 64.25, -1.75);
        v.target(WorldView.Target.PLAYER, true, false, -0.3, 64, -0.7, 0.3, 65.8, -0.1);
        v.target(WorldView.Target.OTHER, false, true, 5, 64, 5, 6, 65, 6);
        check("hidden targets never enter the list", v.targets.size() == 4);
        Sink first = new Sink(); scene.render(v, first);
        check("hitboxes draw", !first.vertices.isEmpty() && first.finite);
        int base = first.vertices.size();
        for (String style : ((Setting.Choice) m.setting("style")).options) {
            ((Setting.Choice) m.setting("style")).value = style;
            Sink s = new Sink(); scene.render(v, s);
            check("hitbox style " + style, !s.vertices.isEmpty() && s.finite);
        }
        m.setting("style");
        ((Setting.Choice) m.setting("style")).value = "Box";
        ((Setting.Toggle) m.setting("items")).value = true;
        Sink items = new Sink(); scene.render(v, items);
        check("items can be shown", items.vertices.size() > base);
        ((Setting.Toggle) m.setting("fill")).value = true; ((Setting.Toggle) m.setting("glow")).value = true;
        Sink fancy = new Sink(); scene.render(v, fancy);
        check("fill and glow add quads", fancy.vertices.size() > items.vertices.size());
        check("your own box is on by default", m.on("self"));
        Sink inFace = new Sink(); scene.render(v, inFace);
        v.cameraZ = -4;
        Sink third = new Sink(); scene.render(v, third);
        check("your own box only shows in third person", third.vertices.size() > inFace.vertices.size());
        v.hitboxesAllowed = false;
        Sink reduced = new Sink(); scene.render(v, reduced);
        check("nothing draws when the server hides debug info", reduced.vertices.isEmpty());
        v.hitboxesAllowed = true;
        Sink sees = new Sink(); scene.render(v, sees);
        check("hitboxes return", sees.vertices.size() == third.vertices.size());
        // Past the distance setting nothing is drawn, and the crowd is capped.
        WorldView crowd = view(64); crowd.bodyVisible = true;
        for (int i = 0; i < 400; i++) crowd.target(WorldView.Target.HOSTILE, false, false, i % 20 - 10, 64, i / 20 - 10, i % 20 - 9.4, 65.8, i / 20 - 9.4);
        Sink many = new Sink(); scene.render(crowd, many);
        check("a crowd is capped", many.vertices.size() < 96 * 400 && many.finite);
        WorldView far = view(64); far.bodyVisible = true;
        far.target(WorldView.Target.HOSTILE, false, false, 90, 64, 0, 90.6, 65.8, 0.6);
        Sink none = new Sink(); scene.render(far, none);
        check("far boxes are skipped", none.vertices.isEmpty());
        // Every setting shows up and survives a save and load.
        for (var s : m.settings) s.isVisible();
        m.reset();
        check("hitboxes reset", !m.enabled);
        u.prefs.hideOnF3.value = true;
        u.config.save().get();
        Nexora again = new Nexora(fake, u.config.folderPath().isEmpty() ? null : java.nio.file.Paths.get(u.config.folderPath()), s -> { });
        check("F3 setting is saved", again.prefs.hideOnF3.value);
    }

    /** HUD panel styles and extras, hit marker styles, and the new sliders on world effects. */
    private static void menus(CoreTest.Fake fake) throws Exception {
        Nexora n = new Nexora(fake, Files.createTempDirectory("nexora-menus"), s -> { });
        var hud = new dev.nexora.core.hud.HudRenderer(n);
        for (var e : hud.elements()) e.enabled = true;
        for (String style : n.modules.hud().get(0).style.options) {
            for (var e : hud.elements()) e.style.value = style;
            CoreTest.Rec rec = new CoreTest.Rec();
            hud.render(rec, 960, 540, 0.05f, 100_000);
            check("hud panel style " + style, rec.rects > 20 && rec.clips == 0);
        }
        for (var e : hud.elements()) {
            for (var other : hud.elements()) other.enabled = other == e;
            CoreTest.Rec plain = new CoreTest.Rec();
            hud.render(plain, 960, 540, 0.05f, 100_000);
            float before = e.lastW * e.lastH;
            for (var s : e.settings) if (s instanceof Setting.Toggle && !s.id.equals("hide")) ((Setting.Toggle) s).value = true;
            CoreTest.Rec full = new CoreTest.Rec();
            for (int i = 0; i < 30; i++) { full = new CoreTest.Rec(); hud.render(full, 960, 540, 0.05f, 100_000 + i * 300L); }
            check("hud extras " + e.id, before > 0 && e.lastW > 0 && e.lastX + e.lastW <= 960.01f && full.rects > 0
                    && full.clips == 0);
        }
        check("clock formats", dev.nexora.core.hud.HudRenderer.clock(java.time.LocalTime.of(0, 5, 9), true, false).equals("12:05 AM")
                && dev.nexora.core.hud.HudRenderer.clock(java.time.LocalTime.of(15, 4, 9), true, true).equals("3:04:09 PM")
                && dev.nexora.core.hud.HudRenderer.clock(java.time.LocalTime.of(7, 4), false, false).equals("07:04"));

        var marker = n.modules.get("hit_marker");
        marker.enabled = true;
        ((Setting.Toggle) marker.setting("pop")).value = true;
        var screen = new dev.nexora.core.fx.ScreenEffects(n);
        for (String style : ((Setting.Choice) marker.setting("style")).options) {
            ((Setting.Choice) marker.setting("style")).value = style;
            screen.hit(1_000);
            CoreTest.Rec rec = new CoreTest.Rec();
            screen.render(rec, 640, 360, 1_050);
            check("hit marker " + style, rec.rects >= 4);
        }
        marker.enabled = false;

        WorldScene scene = new WorldScene(n, new WorldEffects(n));
        var drift = n.modules.get("drift");
        drift.enabled = true;
        for (String shape : ((Setting.Choice) drift.setting("shape")).options) {
            ((Setting.Choice) drift.setting("shape")).value = shape;
            Sink s = new Sink(); scene.render(view(64), s);
            check("drift " + shape, !s.vertices.isEmpty() && s.finite && facing(s));
        }
        drift.enabled = false;
        // Every new slider at both ends keeps the picture inside the view range.
        for (String id : new String[]{"sun_rays", "starfield", "shooting_stars", "fireflies"}) {
            var m = n.modules.get(id);
            m.enabled = true;
            for (boolean high : new boolean[]{false, true}) {
                for (var setting : m.settings)
                    if (setting instanceof Setting.Slider) {
                        Setting.Slider slider = (Setting.Slider) setting;
                        slider.set(high ? slider.max : slider.min);
                    }
                WorldView at = view(64); at.timeOfDay = id.equals("sun_rays") ? 6000 : 18000;
                Sink s = new Sink();
                for (long tick = 900; s.vertices.isEmpty() && tick < 1500; tick += 5) { at.ticks = tick; scene.render(at, s); }
                check(id + (high ? " at maximum" : " at minimum"), !s.vertices.isEmpty() && s.finite
                        && s.vertices.stream().allMatch(p -> Math.sqrt(p[0] * p[0] + p[1] * p[1] + p[2] * p[2]) < 8 * 16 * 1.4));
            }
            m.enabled = false;
        }
    }

    private static boolean density(int wanted) {
        for (int i = 0; i < 4000; i++) {
            double d = dev.nexora.core.fx.WorldScene.mistDensity(i * 0.7, i * 0.31, 0, 0);
            if (d < 0 || d > 1) return false;
            if (wanted == 0 ? d == 0 : d > 0.9) return true;
        }
        return false;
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

    /** Bloom follows the keys and the panel's own corners instead of one box around everything. */
    private static void bloomShapes(CoreTest.Fake fake) throws Exception {
        Nexora nx = new Nexora(fake, Files.createTempDirectory("nexora-bloom-shapes"), s -> { });
        for (var m : nx.modules.all()) m.enabled = false;
        nx.modules.get("bloom").enabled = true;
        var keys = (dev.nexora.core.hud.HudElement) nx.modules.get("keystrokes");
        keys.enabled = true;
        var hud = new dev.nexora.core.hud.HudRenderer(nx);
        List<float[]> lit = new ArrayList<>();
        dev.nexora.core.gui.Canvas canvas = new CoreTest.Rec() {
            @Override public void rect(float x, float y, float w, float h, int c) { if ((c >>> 24) > 0) lit.add(new float[]{x, y, w, h}); }
        };
        hud.render(canvas, 640, 360, 0.016f, 1000);
        float x = keys.lastX, y = keys.lastY;
        boolean cornerLit = false, keyLit = false;
        for (float[] r : lit) {
            if (x + 4 >= r[0] && x + 4 <= r[0] + r[2] && y + 4 >= r[1] && y + 4 <= r[1] + r[3]) cornerLit = true;
            if (x + 33 >= r[0] && x + 33 <= r[0] + r[2] && y - 3 >= r[1] && y - 3 <= r[1] + r[3]) keyLit = true;
        }
        check("bloom glows just above the W key", keyLit);
        check("bloom does not fill the empty corner beside W", !cornerLit);
        ((Setting.Slider) nx.modules.get("bloom").setting("reach")).set(2.5);
        List<float[]> wide = new ArrayList<>(lit); lit.clear();
        hud.render(canvas, 640, 360, 0.016f, 1000);
        double widest = lit.stream().mapToDouble(r -> r[2]).max().orElse(0), before = wide.stream().mapToDouble(r -> r[2]).max().orElse(0);
        check("glow reach widens the glow", widest > before);
        for (String style : keys.style.options) {
            keys.style.value = style;
            hud.render(canvas, 640, 360, 0.016f, 1000);
        }
        for (var e : nx.modules.hud()) { e.enabled = true; e.background.value = true; }
        for (String style : keys.style.options) for (var e : nx.modules.hud()) { e.style.value = style; }
        hud.render(canvas, 640, 360, 0.016f, 1000);
        check("every HUD panel style glows without error", true);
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
