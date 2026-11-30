package dev.nexora.core.hud;

import dev.nexora.core.*;
import dev.nexora.core.Platform.Input;
import dev.nexora.core.gui.Canvas;
import dev.nexora.core.media.Artwork;
import dev.nexora.core.media.NowPlaying;
import java.util.List;

/** Draws HUD widgets in-game and in the editor. Strings are rebuilt only when their value changes. */
public final class HudRenderer {
    private final Nexora nx;
    private final List<HudElement> elements;
    private static final Input[] INPUTS = Input.values();
    private final float[] press = new float[INPUTS.length];

    private int fpsV = -1, pingV = -2, lcps = -1, rcps = -1;
    private String fpsS = "", pingS = "", cpsS = "";
    private long coordKey = Long.MIN_VALUE;
    private String xS = "", yS = "", zS = "";

    public HudRenderer(Nexora nx) {
        this.nx = nx;
        this.elements = nx.modules.hud();
    }

    public List<HudElement> elements() { return elements; }

    private NowPlaying music = NowPlaying.of(NowPlaying.Status.CONNECTING);
    /** The HUD editor shows hidden widgets so they can still be placed. */
    boolean editing;

    /** @param editing draw every enabled element even without a world */
    public void render(Canvas c, float sw, float sh, float dt, long nowMs) {
        float k = 1 - (float) Math.exp(-Math.min(dt, 0.1f) * 22);
        for (Input in : INPUTS) {
            float target = nx.platform.pressed(in) ? 1 : 0;
            press[in.ordinal()] += (target - press[in.ordinal()]) * k;
        }
        update(nowMs);
        nx.larp.advance(nowMs);
        int accent = nx.prefs.accentColor();
        dev.nexora.core.Module bloom = nx.modules.get("bloom");
        for (int i = 0; i < elements.size(); i++) {
            HudElement e = elements.get(i);
            if (!e.enabled) continue;
            if (e.id.equals("spotify")) {
                // Asking is what keeps the reader running, so it stops once the widget is switched off.
                music = nx.media.current();
                if (!editing && e.on("hide") && !music.hasTrack()) {
                    e.lastW = e.lastH = 0;
                    continue;
                }
            }
            float s = e.scale.f();
            float w = width(c, e) * s, h = height(e) * s;
            float x = Math.max(0, sw - w) * e.fx, y = Math.max(0, sh - h) * e.fy;
            e.lastX = x; e.lastY = y; e.lastW = w; e.lastH = h;
            float a = e.opacity.f();
            if (bloom.enabled && bloom.on("hud") && e.background.value && !nx.effectsPaused())
                c.halo(x, y, w, h, 5 * s, bloom.color("color", accent) & 0xFFFFFF,
                        (float) bloom.num("intensity") * 2 * nx.glowScale(nowMs));
            draw(c, e, x, y, w, h, s, a, e.tint.resolve(accent), nowMs);
        }
    }

    private void update(long now) {
        Platform p = nx.platform;
        if (p.fps() != fpsV) { fpsV = p.fps(); fpsS = Integer.toString(fpsV); }
        if (p.ping() != pingV) { pingV = p.ping(); pingS = pingV < 0 ? "--" : pingV + " ms"; }
        int l = nx.leftClicks.cps(now), r = nx.rightClicks.cps(now);
        if (l != lcps || r != rcps) { lcps = l; rcps = r; cpsS = l + " | " + r; }
        boolean dec = nx.modules.get("coords").on("decimals");
        double m = dec ? 10 : 1;
        long key = ((long) Math.floor(p.x() * m) * 73856093L) ^ ((long) Math.floor(p.y() * m) * 19349663L)
                ^ ((long) Math.floor(p.z() * m) * 83492791L) ^ (dec ? 1 : 0);
        if (key != coordKey) {
            coordKey = key;
            xS = coord(p.x(), dec); yS = coord(p.y(), dec); zS = coord(p.z(), dec);
        }
    }

    private static String coord(double v, boolean dec) {
        return dec ? Double.toString(Math.floor(v * 10) / 10) : Long.toString((long) Math.floor(v));
    }

    private float width(Canvas c, HudElement e) {
        switch (e.id) {
            case "coords": return Math.max(72, 24 + Math.max(c.textWidth(xS, 9), Math.max(c.textWidth(yS, 9), c.textWidth(zS, 9))));
            case "keystrokes": return 70;
            case "spotify": return 172;
            case "player_hud": return Math.max(110, 42 + c.textWidth(nx.platform.username(), 9));
            case "larp_wallet": case "larp_ticker": case "mining_rig": case "hodl_timer":
                return LarpWidgets.width(c, nx, e);
            default: return 34 + c.textWidth(value(e), 9);
        }
    }

    private float height(HudElement e) {
        switch (e.id) {
            case "coords": return 40;
            case "spotify": return 46;
            case "larp_wallet": case "larp_ticker": case "mining_rig": case "hodl_timer": return LarpWidgets.height(e);
            case "keystrokes": return 68 + (e.on("space") ? 14 : 0) + (e.on("sprint") || e.on("sneak") ? 14 : 0);
            case "player_hud": return Math.max(34, 18 + 10 * ((e.on("health") ? 1 : 0) + (e.on("ping_line") ? 1 : 0) + (e.on("facing") ? 1 : 0)));
            default: return 18;
        }
    }

    private String value(HudElement e) {
        return e.id.equals("fps") ? fpsS : e.id.equals("ping") ? pingS : e.id.equals("cps") ? cpsS : "";
    }

    private static String label(HudElement e) {
        return e.id.equals("fps") ? "FPS" : e.id.equals("ping") ? "PING" : e.id.equals("cps") ? "CPS" : "";
    }

    private void panel(Canvas c, HudElement e, float x, float y, float w, float h, float s, float a) {
        if (e.background.value) c.round(x, y, w, h, 5 * s, Canvas.alpha(0xC80C0E14, a));
    }

    private void draw(Canvas c, HudElement e, float x, float y, float w, float h, float s, float a, int col, long now) {
        int white = Canvas.alpha(0xFFF0F2F8, a), tint = Canvas.alpha(col, a);
        switch (e.id) {
            case "coords": {
                panel(c, e, x, y, w, h, s, a);
                String[] axes = {"X", "Y", "Z"};
                for (int i = 0; i < 3; i++) {
                    float ly = y + (5 + i * 11) * s;
                    c.text(axes[i], x + 7 * s, ly, 9 * s, tint);
                    c.text(i == 0 ? xS : i == 1 ? yS : zS, x + 18 * s, ly, 9 * s, white);
                }
                break;
            }
            case "keystrokes": keystrokes(c, e, x, y, s, a, col, now); break;
            case "spotify": spotify(c, e, x, y, w, h, s, a, col, now); break;
            case "player_hud": playerHud(c, e, x, y, w, h, s, a, col); break;
            case "larp_wallet": case "larp_ticker": case "mining_rig": case "hodl_timer":
                panel(c, e, x, y, w, h, s, a);
                LarpWidgets.draw(c, nx, e, x, y, w, h, s, a, col);
                break;
            default: {
                panel(c, e, x, y, w, h, s, a);
                c.text(label(e), x + 7 * s, y + 5.5f * s, 7.5f * s, tint);
                c.text(value(e), x + w - 7 * s - c.textWidth(value(e), 9 * s), y + 4.5f * s, 9 * s, white);
            }
        }
    }

    private void key(Canvas c, HudElement e, Input in, String label, String sub, float x, float y, float w, float h, float s, float a, int col) {
        float p = press[in.ordinal()];
        float inset = p * 0.8f * s;
        int base = e.background.value ? 0xC80C0E14 : 0x00000000;
        c.round(x + inset, y + inset, w - 2 * inset, h - 2 * inset, 4 * s, Canvas.alpha(Canvas.mix(base, col, p), a));
        if (!e.background.value) c.outline(x, y, w, h, 4 * s, Canvas.alpha(0x66FFFFFF, a));
        int text = Canvas.alpha(Canvas.mix(0xFFF0F2F8, 0xFF0B0C12, p), a);
        float size = (h < 14 * s ? 6.5f : 8.5f) * s;
        if (sub == null) c.textCentered(label, x + w / 2, y + (h - size) / 2, size, text);
        else {
            c.textCentered(label, x + w / 2, y + 3 * s, 7.5f * s, text);
            c.textCentered(sub, x + w / 2, y + 12.5f * s, 5.5f * s, text);
        }
    }

    private void keystrokes(Canvas c, HudElement e, float x, float y, float s, float a, int col, long now) {
        float u = 22 * s, g = 2 * s;
        key(c, e, Input.FORWARD, "W", null, x + u + g, y, u, u, s, a, col);
        key(c, e, Input.LEFT, "A", null, x, y + u + g, u, u, s, a, col);
        key(c, e, Input.BACK, "S", null, x + u + g, y + u + g, u, u, s, a, col);
        key(c, e, Input.RIGHT, "D", null, x + 2 * (u + g), y + u + g, u, u, s, a, col);
        float row = y + 2 * (u + g), half = (70 * s - g) / 2;
        boolean clicks = e.on("clicks");
        key(c, e, Input.ATTACK_BUTTON, "LMB", clicks ? lcps + " CPS" : null, x, row, half, 20 * s, s, a, col);
        key(c, e, Input.USE_BUTTON, "RMB", clicks ? rcps + " CPS" : null, x + half + g, row, half, 20 * s, s, a, col);
        row += 22 * s;
        if (e.on("space")) {
            key(c, e, Input.JUMP, "SPACE", null, x, row, 70 * s, 12 * s, s, a, col);
            row += 14 * s;
        }
        boolean sp = e.on("sprint"), sn = e.on("sneak");
        if (sp) key(c, e, Input.SPRINT, "SPRINT", null, x, row, sn ? half : 70 * s, 12 * s, s, a, col);
        if (sn) key(c, e, Input.SNEAK, "SNEAK", null, sp ? x + half + g : x, row, sp ? half : 70 * s, 12 * s, s, a, col);
    }

    private void spotify(Canvas c, HudElement e, float x, float y, float w, float h, float s, float a, int col, long now) {
        panel(c, e, x, y, w, h, s, a);
        float tile = 34 * s, tx = x + 6 * s, ty = y + 6 * s;
        if (music.hasTrack() && music.art != null && e.on("cover")) cover(c, music.art, tx, ty, tile, a);
        else {
            boolean playing = music.status == NowPlaying.Status.PLAYING;
            c.round(tx, ty, tile, tile, 6 * s, Canvas.alpha(col, a * 0.22f));
            // Decoration that shows play or pause; it does not follow the sound.
            for (int i = 0; i < 4; i++) {
                double wave = playing && e.on("bars") && !nx.effectsPaused()
                        ? 0.5 + 0.5 * Math.sin((now % 100_000) / 1000.0 * (6.1 + i * 1.7) + i * 2.1) : i % 2 == 0 ? 0.25 : 0.55;
                float bar = (float) (5 + 15 * wave) * s;
                c.round(tx + (8 + i * 5.2f) * s, ty + tile - 7 * s - bar, 3 * s, bar, 1.4f * s, Canvas.alpha(col, a));
            }
        }
        float left = x + 46 * s, room = w - 53 * s;
        String title, second;
        if (music.hasTrack()) {
            title = music.title;
            String artist = e.on("artist") ? music.artist : "";
            second = music.status == NowPlaying.Status.PAUSED
                    ? nx.lang.t("Paused") + (artist.isEmpty() ? "" : "  •  " + artist) : artist;
        } else if (music.status == NowPlaying.Status.CONNECTING) {
            title = "Spotify";
            second = nx.lang.t("Connecting...");
        } else if (music.status == NowPlaying.Status.NOTHING) {
            title = "Spotify";
            second = nx.lang.t("Nothing playing");
        } else {
            title = nx.lang.t("Can't read Spotify");
            second = nx.lang.t(nx.media.help());
        }
        boolean progress = e.on("progress") && music.hasTrack() && music.duration > 0;
        int white = Canvas.alpha(0xFFF0F2F8, a), muted = Canvas.alpha(0xFFB4B9CA, a);
        float titleY = y + (progress ? 7 : second.isEmpty() ? 18 : 12) * s;
        c.text(c.fit(title, 9 * s, room), left, titleY, 9 * s, white);
        if (!second.isEmpty()) c.text(c.fit(second, 7 * s, room), left, titleY + (progress ? 11.5f : 14) * s, 7 * s, muted);
        if (progress) {
            double at = music.positionAt(System.currentTimeMillis());
            String from = NowPlaying.time(at), to = NowPlaying.time(music.duration);
            float row = y + 32.5f * s, size = 6 * s, end = x + w - 7 * s;
            c.text(from, left, row, size, muted);
            c.text(to, end - c.textWidth(to, size), row, size, muted);
            float barX = left + Math.max(c.textWidth(from, size), 13 * s) + 4 * s;
            float barW = end - Math.max(c.textWidth(to, size), 13 * s) - 4 * s - barX;
            c.round(barX, row + 2 * s, barW, 2.5f * s, 1.2f * s, Canvas.alpha(0x44FFFFFF, a));
            c.round(barX, row + 2 * s, Math.max(2.5f * s, barW * (float) (at / music.duration)), 2.5f * s, 1.2f * s,
                    Canvas.alpha(col, a));
        }
    }

    /**
     * Draws the cover as a grid of small squares, about one per screen pixel, with rounded corners.
     * The platforms batch rectangles, so this needs no texture code in either game version.
     */
    private static void cover(Canvas c, Artwork art, float x, float y, float size, float a) {
        int n = Math.max(8, Math.min(Artwork.SIZE, Math.round(size / c.px)));
        int[] pixels = art.pixels(n);
        float radius = n * 0.16f;
        for (int row = 0; row < n; row++) {
            float top = y + size * row / n, height = y + size * (row + 1) / n - top;
            int runStart = 0, runColor = 0;
            for (int i = 0; i <= n; i++) {
                int color = 0;
                if (i < n) {
                    // How far this square is into a corner's rounded-off area.
                    float dx = Math.max(0, radius - Math.min(i + 0.5f, n - i - 0.5f));
                    float dy = Math.max(0, radius - Math.min(row + 0.5f, n - row - 0.5f));
                    float inside = Math.max(0, Math.min(1, radius - (float) Math.sqrt(dx * dx + dy * dy) + 0.5f));
                    color = Canvas.alpha(pixels[row * n + i], a * inside);
                }
                // Neighbours of the same colour are drawn as one rectangle.
                if (i == n || color != runColor) {
                    if (i > runStart && runColor >>> 24 != 0) {
                        float from = x + size * runStart / n;
                        c.rect(from, top, x + size * i / n - from, height, runColor);
                    }
                    runStart = i;
                    runColor = color;
                }
            }
        }
    }

    private void playerHud(Canvas c, HudElement e, float x, float y, float w, float h, float s, float a, int col) {
        Platform p = nx.platform;
        panel(c, e, x, y, w, h, s, a);
        if (!c.head(p.username(), x + 6 * s, y + 6 * s, 22 * s)) c.round(x + 6 * s, y + 6 * s, 22 * s, 22 * s, 4 * s, Canvas.alpha(col, a * 0.5f));
        float tx = x + 34 * s, ly = y + 6 * s;
        c.text(p.username(), tx, ly, 9 * s, Canvas.alpha(0xFFF0F2F8, a));
        ly += 12 * s;
        int muted = Canvas.alpha(0xFFB4B9CA, a);
        if (e.on("health")) { c.text("Health " + Math.round(p.health() * 10) / 10f, tx, ly, 7 * s, Canvas.alpha(col, a)); ly += 10 * s; }
        if (e.on("ping_line")) { c.text("Ping " + pingS, tx, ly, 7 * s, muted); ly += 10 * s; }
        if (e.on("facing")) c.text("Facing " + facing(p.yaw()), tx, ly, 7 * s, muted);
    }

    /** Minecraft yaw 0 faces south (+Z) and increases clockwise. */
    public static String facing(float yaw) {
        String[] d = {"South", "West", "North", "East"};
        return d[Math.floorMod(Math.round(yaw / 90f), 4)];
    }
}
