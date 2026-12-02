package dev.nexora.core.hud;

import dev.nexora.core.*;
import dev.nexora.core.Platform.Input;
import dev.nexora.core.gui.Canvas;
import dev.nexora.core.media.Artwork;
import dev.nexora.core.media.NowPlaying;
import java.util.ArrayList;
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
    private static final int GOOD = 0xFF35D07F, FAIR = 0xFFF2C94C, POOR = 0xFFFF5566;
    private final int[] history = new int[48];
    private int samples, newest;
    private long sampledAt;
    private int peakLeft, peakRight;
    private String clockS = "";
    private long clockKey = Long.MIN_VALUE;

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
        measureSpeed(nowMs);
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
                bloom(c, e, x, y, w, h, s, bloom.color("color", accent) & 0xFFFFFF,
                        (float) bloom.num("intensity") * 2 * nx.glowScale(nowMs), (float) bloom.num("reach"));
            draw(c, e, x, y, w, h, s, a, e.tint.resolve(accent), nowMs);
        }
    }

    /** Shapes to glow around, as {x, y, w, h, radius}; filled by bloom() and by the key layout. */
    private List<float[]> shapes;

    /**
     * Glow that follows the real outline: one shape per key for Keystrokes, otherwise the panel itself with
     * the corner radius of its style, so it never turns into a box around round or square parts.
     */
    private void bloom(Canvas c, HudElement e, float x, float y, float w, float h, float s, int rgb, float strength,
                       float reach) {
        List<float[]> list = new ArrayList<>();
        if (e.id.equals("keystrokes")) {
            shapes = list;
            keystrokes(c, e, x, y, s, 1, 0, 0);
            shapes = null;
            strength *= 0.85f;
        } else {
            String style = e.style.value;
            float r = style.equals("Pill") ? Math.min(h / 2, 12 * s) : style.equals("Gradient") ? 0
                    : style.equals("Accent bar") ? 2 * s : 5 * s;
            list.add(new float[]{x, y, w, h, r});
        }
        for (float[] shape : list) c.bloom(shape[0], shape[1], shape[2], shape[3], shape[4], rgb, strength, reach);
    }

    private void update(long now) {
        Platform p = nx.platform;
        if (p.fps() != fpsV) { fpsV = p.fps(); fpsS = Integer.toString(fpsV); }
        if (p.ping() != pingV) { pingV = p.ping(); pingS = pingV < 0 ? "--" : pingV + " ms"; }
        int l = nx.leftClicks.cps(now), r = nx.rightClicks.cps(now);
        if (l != lcps || r != rcps) { lcps = l; rcps = r; cpsS = l + " | " + r; }
        if (now - sampledAt >= 250 || now < sampledAt) {
            sampledAt = now;
            newest = (newest + 1) % history.length;
            history[newest] = Math.max(0, p.fps());
            samples = Math.min(history.length, samples + 1);
        }
        peakLeft = Math.max(peakLeft, l);
        peakRight = Math.max(peakRight, r);
        dev.nexora.core.Module clock = nx.modules.get("clock");
        boolean twelve = clock.pick("format").equals("12-hour"), seconds = clock.on("seconds");
        long key2 = now / 1000 * 4 + (twelve ? 2 : 0) + (seconds ? 1 : 0);
        if (key2 != clockKey) {
            clockKey = key2;
            clockS = clock(java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalTime(),
                    twelve, seconds);
        }
        boolean dec = nx.modules.get("coords").on("decimals");
        double m = dec ? 10 : 1;
        long key = ((long) Math.floor(p.x() * m) * 73856093L) ^ ((long) Math.floor(p.y() * m) * 19349663L)
                ^ ((long) Math.floor(p.z() * m) * 83492791L) ^ (dec ? 1 : 0);
        if (key != coordKey) {
            coordKey = key;
            xS = coord(p.x(), dec); yS = coord(p.y(), dec); zS = coord(p.z(), dec);
        }
    }

    public static String clock(java.time.LocalTime time, boolean twelve, boolean seconds) {
        int hour = twelve ? (time.getHour() + 11) % 12 + 1 : time.getHour();
        String out = (twelve ? Integer.toString(hour) : two(hour)) + ":" + two(time.getMinute());
        if (seconds) out += ":" + two(time.getSecond());
        return twelve ? out + (time.getHour() < 12 ? " AM" : " PM") : out;
    }

    private static String two(int v) { return v < 10 ? "0" + v : Integer.toString(v); }

    private String coordLine() { return "X " + xS + "   Y " + yS + "   Z " + zS; }

    private static String coord(double v, boolean dec) {
        return dec ? Double.toString(Math.floor(v * 10) / 10) : Long.toString((long) Math.floor(v));
    }

    private float width(Canvas c, HudElement e) {
        switch (e.id) {
            case "coords":
                if (e.pick("layout").equals("One line"))
                    return 14 + c.textWidth(coordLine(), 9) + (e.on("facing") ? 46 : 0);
                return Math.max(e.on("facing") ? 96 : 72,
                        24 + Math.max(c.textWidth(xS, 9), Math.max(c.textWidth(yS, 9), c.textWidth(zS, 9)))
                                + (e.on("facing") ? 34 : 0));
            case "fps": return Math.max(e.on("graph") ? 72 : 0, 34 + c.textWidth(fpsS, 9));
            case "ping": return 41 + c.textWidth(pingS, 9) + (e.on("bars") ? 18 : 0);
            case "cps": return Math.max(e.on("peak") ? 68 : 0, 34 + c.textWidth(cpsS, 9));
            case "clock": return 14 + c.textWidth(clockS, 10);
            case "armor": return 78;
            case "combo": return 70;
            case "gametime": return 14 + c.textWidth(gameTime(e), 10);
            case "speed": return 34 + c.textWidth(speedS, 9);
            case "compass": return (float) e.num("width");
            case "keystrokes": return 70;
            case "spotify": return 172;
            case "player_hud": return Math.max(110, 42 + c.textWidth(nx.platform.username(), 9));
            case "larp_wallet": case "larp_ticker": case "mining_rig": case "hodl_timer":
            case "fear_greed": case "halving": case "larp_news": case "pizza_index":
                return LarpWidgets.width(c, nx, e);
            default: return 34 + c.textWidth(value(e), 9);
        }
    }

    private float height(HudElement e) {
        switch (e.id) {
            case "coords": return e.pick("layout").equals("One line") ? 18 : 40;
            case "fps": return e.on("graph") ? 34 : 18;
            case "cps": return e.on("peak") ? 28 : 18;
            case "compass": return 24;
            case "armor": return 36;
            case "combo": return 30;
            case "spotify": return 46;
            case "larp_wallet": case "larp_ticker": case "mining_rig": case "hodl_timer":
            case "fear_greed": case "halving": case "larp_news": case "pizza_index": return LarpWidgets.height(e);
            case "keystrokes": return 68 + (e.on("space") ? 14 : 0) + (e.on("sprint") || e.on("sneak") ? 14 : 0);
            case "player_hud": return Math.max(34, 18 + 10 * ((e.on("health") ? 1 : 0) + (e.on("ping_line") ? 1 : 0) + (e.on("facing") ? 1 : 0)));
            default: return 18;
        }
    }

    private String value(HudElement e) {
        if (e.id.equals("speed")) return speedS;
        return e.id.equals("fps") ? fpsS : e.id.equals("ping") ? pingS : e.id.equals("cps") ? cpsS : "";
    }

    private static String label(HudElement e) {
        if (e.id.equals("speed")) return "SPEED";
        return e.id.equals("fps") ? "FPS" : e.id.equals("ping") ? "PING" : e.id.equals("cps") ? "CPS" : "";
    }

    private void panel(Canvas c, HudElement e, float x, float y, float w, float h, float s, float a, int col) {
        if (e.background.value) backdrop(c, e.style.value, x, y, w, h, 5 * s, s, a, col, 0xC80C0E14);
    }

    /** One background in the chosen panel style. */
    private static void backdrop(Canvas c, String style, float x, float y, float w, float h, float r, float s, float a,
                                 int col, int base) {
        switch (style) {
            case "Pill":
                c.round(x, y, w, h, Math.min(h / 2, 12 * s), Canvas.alpha(base, a));
                break;
            case "Outline":
                c.round(x, y, w, h, r, Canvas.alpha(base, a * 0.35f));
                c.outline(x, y, w, h, r, Canvas.alpha(col, a * 0.9f));
                break;
            case "Accent bar":
                c.round(x, y, w, h, r * 0.4f, Canvas.alpha(base, a));
                c.rect(x, y + r * 0.4f, 2 * s, h - r * 0.8f, Canvas.alpha(col, a));
                break;
            case "Gradient": {
                // Square cornered, so the colour can run cleanly from edge to edge.
                int strips = 20, end = Canvas.mix(base, 0xE6000000 | (col & 0xFFFFFF), 0.42f);
                for (int i = 0; i < strips; i++)
                    c.rect(x + w * i / strips, y, w / strips, h, Canvas.alpha(Canvas.mix(base, end, (i + 0.5f) / strips), a));
                c.rect(x, y + h - 1.2f * s, w, 1.2f * s, Canvas.alpha(col, a * 0.85f));
                break;
            }
            default:
                c.round(x, y, w, h, r, Canvas.alpha(base, a));
        }
    }

    /** A label on the left and its value on the right: the top row of the small widgets. */
    private void row(Canvas c, HudElement e, float x, float y, float right, float s, int tint, int white) {
        c.text(label(e), x + 7 * s, y + 5.5f * s, 7.5f * s, tint);
        c.text(value(e), right - c.textWidth(value(e), 9 * s), y + 4.5f * s, 9 * s, white);
    }

    private void graph(Canvas c, float x, float y, float w, float h, float a, int col) {
        int top = 1;
        for (int i = 0; i < samples; i++) top = Math.max(top, history[(newest - i + history.length) % history.length]);
        float bar = w / history.length;
        for (int i = 0; i < samples; i++) {
            float tall = Math.max(1, h * history[(newest - i + history.length) % history.length] / (float) top);
            c.rect(x + w - bar * (i + 1), y + h - tall, bar * 0.75f, tall, Canvas.alpha(col, a * (0.9f - 0.5f * i / history.length)));
        }
    }

    /** A strip of headings that slides as you turn, with north, east, south and west marked. */
    private void compass(Canvas c, float x, float y, float w, float h, float s, float a, int col, int white) {
        float yaw = nx.platform.yaw(), middle = x + w / 2;
        // Degrees from north, clockwise: Minecraft's yaw 0 faces south.
        float heading = ((yaw + 180) % 360 + 360) % 360;
        float perDegree = (w - 12 * s) / 150f;
        String[] names = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        for (int mark = 0; mark < 360; mark += 15) {
            float away = ((mark - heading + 540) % 360) - 180;
            if (Math.abs(away) > 75) continue;
            float px = middle + away * perDegree, fade = a * Math.max(0, 1 - (float) Math.pow(Math.abs(away) / 78, 3));
            if (mark % 45 == 0) {
                String name = names[mark / 45];
                float size = (mark % 90 == 0 ? 9 : 6.5f) * s;
                c.textCentered(name, px, y + (mark % 90 == 0 ? 8 : 9.5f) * s, size,
                        Canvas.alpha(mark == 0 ? col : 0xFFF0F2F8, fade));
            } else c.rect(px - 0.5f * s, y + 10 * s, s, 5 * s, Canvas.alpha(white, fade * 0.45f));
        }
        c.rect(middle - 0.75f * s, y + 2 * s, 1.5f * s, 5 * s, Canvas.alpha(col, a));
        c.rect(middle - 0.75f * s, y + h - 6 * s, 1.5f * s, 4 * s, Canvas.alpha(col, a));
    }

    private void draw(Canvas c, HudElement e, float x, float y, float w, float h, float s, float a, int col, long now) {
        int white = Canvas.alpha(e.text.resolve(nx.prefs.accentColor()), a), tint = Canvas.alpha(col, a);
        // Keystrokes draws a panel per key instead.
        if (!e.id.equals("keystrokes")) panel(c, e, x, y, w, h, s, a, col);
        switch (e.id) {
            case "coords": {
                String way = nx.lang.t(facing(nx.platform.yaw()));
                if (e.pick("layout").equals("One line")) {
                    c.text(coordLine(), x + 7 * s, y + 4.5f * s, 9 * s, white);
                    if (e.on("facing")) c.text(way, x + w - 7 * s - c.textWidth(way, 7.5f * s), y + 5.5f * s, 7.5f * s, tint);
                    break;
                }
                String[] axes = {"X", "Y", "Z"};
                for (int i = 0; i < 3; i++) {
                    float ly = y + (5 + i * 11) * s;
                    c.text(axes[i], x + 7 * s, ly, 9 * s, tint);
                    c.text(i == 0 ? xS : i == 1 ? yS : zS, x + 18 * s, ly, 9 * s, white);
                }
                if (e.on("facing")) c.text(way, x + w - 7 * s - c.textWidth(way, 7 * s), y + 6 * s, 7 * s, tint);
                break;
            }
            case "keystrokes": keystrokes(c, e, x, y, s, a, col, now); break;
            case "spotify": spotify(c, e, x, y, w, h, s, a, col, now); break;
            case "player_hud": playerHud(c, e, x, y, w, h, s, a, col); break;
            case "larp_wallet": case "larp_ticker": case "mining_rig": case "hodl_timer":
            case "fear_greed": case "halving": case "larp_news": case "pizza_index":
                LarpWidgets.draw(c, nx, e, x, y, w, h, s, a, col, now);
                break;
            case "fps": {
                int shade = white;
                if (e.on("colors")) shade = Canvas.alpha(fpsV >= 60 ? GOOD : fpsV >= 30 ? FAIR : POOR, a);
                row(c, e, x, y, x + w - 7 * s, s, tint, shade);
                if (e.on("graph")) graph(c, x + 6 * s, y + 18 * s, w - 12 * s, 12 * s, a, e.on("colors") ? shade : col);
                break;
            }
            case "ping": {
                int quality = pingV < 0 ? 0 : pingV < 60 ? 4 : pingV < 110 ? 3 : pingV < 180 ? 2 : 1;
                int tone = quality >= 3 ? GOOD : quality == 2 ? FAIR : POOR;
                float right = x + w - 7 * s;
                if (e.on("bars")) {
                    for (int i = 0; i < 4; i++) {
                        float tall = (3 + 2.3f * i) * s, left = right - 13 * s + i * 3.6f * s;
                        c.rect(left, y + 13 * s - tall, 2.4f * s, tall,
                                Canvas.alpha(i < quality ? (e.on("colors") ? tone : col) : 0x44FFFFFF, a));
                    }
                    right -= 18 * s;
                }
                row(c, e, x, y, right, s, tint, e.on("colors") && pingV >= 0 ? Canvas.alpha(tone, a) : white);
                break;
            }
            case "cps": {
                row(c, e, x, y, x + w - 7 * s, s, tint, white);
                if (e.on("peak")) {
                    String best = peakLeft + " | " + peakRight;
                    c.text(nx.lang.t("BEST"), x + 7 * s, y + 18 * s, 6 * s, Canvas.alpha(0xFFB4B9CA, a));
                    c.text(best, x + w - 7 * s - c.textWidth(best, 7 * s), y + 17.5f * s, 7 * s, Canvas.alpha(0xFFB4B9CA, a));
                }
                break;
            }
            case "clock": c.textCentered(clockS, x + w / 2, y + 4 * s, 10 * s, white); break;
            case "gametime": c.textCentered(gameTime(e), x + w / 2, y + 4 * s, 10 * s, white); break;
            case "armor": armor(c, e, x, y, s, a, col); break;
            case "combo": combo(c, e, x, y, w, h, s, a, col, white, now); break;
            case "compass": compass(c, x, y, w, h, s, a, col, white); break;
            default: row(c, e, x, y, x + w - 7 * s, s, tint, white);
        }
    }

    private String speedS = "0.0 b/s";
    private double speedX, speedZ;
    private long speedAt = -1;

    /** Horizontal speed from where you were a moment ago, refreshed a few times a second. */
    private void measureSpeed(long now) {
        Platform p = nx.platform;
        if (speedAt < 0 || now < speedAt) { speedAt = now; speedX = p.x(); speedZ = p.z(); return; }
        if (now - speedAt < 250) return;
        double dx = p.x() - speedX, dz = p.z() - speedZ, seconds = (now - speedAt) / 1000.0;
        double v = Math.sqrt(dx * dx + dz * dz) / seconds;
        // A teleport is not speed.
        if (v > 100) v = 0;
        boolean kmh = nx.modules.get("speed").pick("unit").equals("km/h");
        speedS = Math.round((kmh ? v * 3.6 : v) * 10) / 10.0 + (kmh ? " km/h" : " b/s");
        speedAt = now; speedX = p.x(); speedZ = p.z();
    }

    private String gameTime(HudElement e) {
        long t = nx.platform.worldTime();
        if (t < 0) return "--:--";
        long hours = (t / 1000 + 6) % 24, minutes = (t % 1000) * 60 / 1000;
        boolean twelve = e.pick("format").equals("12-hour");
        long shown = twelve ? (hours + 11) % 12 + 1 : hours;
        String text = (twelve ? Long.toString(shown) : two((int) shown)) + ":" + two((int) minutes) + (twelve ? (hours < 12 ? " AM" : " PM") : "");
        return e.on("day") ? "Day " + (t / 24000 + 1) + "  " + text : text;
    }

    private static final String[] PIECES = {"H", "C", "L", "B"};

    /** Four slim bars, one per armor piece, filling from the bottom. Gaps show nothing worn. */
    private void armor(Canvas c, HudElement e, float x, float y, float s, float a, int col) {
        int[] wear = nx.platform.armorWear();
        for (int i = 0; i < 4; i++) {
            float bx = x + (6 + i * 18) * s, top = y + 4 * s, tall = 18 * s;
            int left = i < wear.length ? wear[i] : -1;
            c.round(bx, top, 12 * s, tall, 2 * s, Canvas.alpha(0x44FFFFFF, a * 0.35f));
            if (left >= 0) {
                float fill = Math.max(2 * s, tall * left / 100f);
                int tone = e.on("colors") ? (left > 55 ? GOOD : left > 25 ? FAIR : POOR) : col;
                c.round(bx, top + tall - fill, 12 * s, fill, 2 * s, Canvas.alpha(tone, a));
            }
            String text = e.on("percent") ? (left < 0 ? "-" : Integer.toString(left)) : PIECES[i];
            c.textCentered(text, bx + 6 * s, y + 25 * s, (e.on("percent") ? 5.5f : 6.5f) * s,
                    Canvas.alpha(left < 0 ? 0xFF6E7488 : 0xFFB4B9CA, a));
        }
    }

    /** A big counter for hits in a row that pops on each new hit and fades when the chain ends. */
    private void combo(Canvas c, HudElement e, float x, float y, float w, float h, float s, float a, int col, int white, long now) {
        long since = now - nx.comboAt;
        boolean live = nx.combo > 0 && since < e.num("timeout") * 1000;
        float fade = live ? 1 : 0.45f;
        String count = live ? "x" + nx.combo : "x0";
        float grow = live && e.on("pulse") ? 1 + 0.28f * Math.max(0, 1 - since / 160f) : 1;
        float size = 14 * s * grow;
        c.textCentered(count, x + w / 2, y + (h - size) / 2 - 3 * s, size, Canvas.alpha(live ? col : 0xFF6E7488, a * fade));
        c.textCentered("COMBO", x + w / 2, y + h - 10 * s, 5.5f * s, Canvas.alpha(0xFFB4B9CA, a * fade));
        if (live) {
            float left = 1 - since / (float) (e.num("timeout") * 1000);
            c.rect(x + 6 * s, y + h - 4 * s, (w - 12 * s) * left, 1.4f * s, Canvas.alpha(col, a));
        }
    }

    private void key(Canvas c, HudElement e, Input in, String label, String sub, float x, float y, float w, float h, float s, float a, int col) {
        if (shapes != null) {
            shapes.add(new float[]{x, y, w, h, e.style.value.equals("Pill") ? Math.min(w, h) / 2 : 4 * s});
            return;
        }
        float p = press[in.ordinal()];
        float inset = p * 0.8f * s;
        if (e.on("glow") && p > 0.02f && !nx.effectsPaused()) c.halo(x, y, w, h, 4 * s, col & 0xFFFFFF, p * a * 1.6f);
        float radius = e.style.value.equals("Pill") ? Math.min(w, h) / 2 : 4 * s;
        if (e.background.value) {
            backdrop(c, e.style.value, x + inset, y + inset, w - 2 * inset, h - 2 * inset, radius, s, a, col, 0xC80C0E14);
            if (p > 0.01f)
                c.round(x + inset, y + inset, w - 2 * inset, h - 2 * inset, radius, Canvas.alpha(col, a * p));
        } else {
            c.round(x + inset, y + inset, w - 2 * inset, h - 2 * inset, 4 * s, Canvas.alpha(Canvas.mix(0, col, p), a));
            c.outline(x, y, w, h, 4 * s, Canvas.alpha(0x66FFFFFF, a));
        }
        int text = Canvas.alpha(Canvas.mix(e.text.resolve(nx.prefs.accentColor()), 0xFF0B0C12, p), a);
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
        int white = Canvas.alpha(e.text.resolve(nx.prefs.accentColor()), a), muted = Canvas.alpha(0xFFB4B9CA, a);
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
        if (!c.head(p.username(), x + 6 * s, y + 6 * s, 22 * s)) c.round(x + 6 * s, y + 6 * s, 22 * s, 22 * s, 4 * s, Canvas.alpha(col, a * 0.5f));
        float tx = x + 34 * s, ly = y + 6 * s;
        c.text(p.username(), tx, ly, 9 * s, Canvas.alpha(e.text.resolve(nx.prefs.accentColor()), a));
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
