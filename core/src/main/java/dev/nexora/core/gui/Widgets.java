package dev.nexora.core.gui;

import dev.nexora.core.*;
import java.util.*;
import java.util.function.Consumer;

/**
 * Immediate-mode UI base. Widgets register hit regions while drawing; input is dispatched
 * against the regions of the last frame, so what is visible is exactly what is clickable.
 */
public abstract class Widgets {
    protected interface Click { void at(float mx, float my, int button); }
    private static final class Region {
        final float x, y, w, h;
        final String id;
        final Click click;
        final boolean drag;
        Region(float x, float y, float w, float h, String id, Click click, boolean drag) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.id = id; this.click = click; this.drag = drag;
        }
    }

    protected final Nexora nx;
    private final List<Region> regions = new ArrayList<>();
    private final Deque<float[]> clips = new ArrayDeque<>();
    private final Map<String, Float> anims = new HashMap<>();
    private Region dragging;
    protected Canvas c;
    protected float mx, my, dt;

    /** Keybind currently waiting for a key. */
    protected Setting.Bind capturing;
    /** Focused text field id, or null. */
    protected String focus;
    protected final Map<String, StringBuilder> fields = new HashMap<>();
    private String openPicker;

    protected int accent;
    protected int[] surf;
    protected static final int TEXT = 0xFFE9E7E2, MUTED = 0xFF96979D, FAINT = 0xFF63646B, GOOD = 0xFF5FC98A;
    /** Text drawn on top of the menu colour. */
    protected static final int INK = 0xFF121315;
    /** The menu is flat and nearly square-cornered. */
    protected static final float R = 2;

    protected Widgets(Nexora nx) { this.nx = nx; }

    /** Ready-made colours, two rows of nine. */
    private static final int[] SWATCHES = {
        0xFFFFFF, 0xDDE6F5, 0xA9C9FF, 0x4D8DFF, 0x27C8E8, 0x35F2A6, 0x3DD68C, 0xA8E05F, 0xF2C94C,
        0xFF9447, 0xF7931A, 0xFF5D6C, 0xFF6FB5, 0xFFC4DA, 0xC65CFF, 0x8B7CFF, 0x2B3A8C, 0x777C86,
    };

    protected void begin(Canvas canvas, float mouseX, float mouseY, float delta) {
        c = canvas; mx = mouseX; my = mouseY; dt = Math.max(0, Math.min(0.1f, delta));
        regions.clear(); clips.clear();
        accent = nx.prefs.menuAccent();
        surf = nx.prefs.surfaces();
    }

    protected String t(String s) { return nx.lang.t(s); }

    /** Exponential easing toward target; frame-rate independent. */
    protected float anim(String id, float target) {
        float v = anims.getOrDefault(id, target);
        v += (target - v) * (1 - (float) Math.exp(-dt * 16));
        if (Math.abs(target - v) < 0.004f) v = target;
        anims.put(id, v);
        return v;
    }
    protected void animFrom(String id, float v) { anims.put(id, v); }

    protected void clip(float x, float y, float w, float h) { c.pushClip(x, y, w, h); clips.push(new float[]{x, y, x + w, y + h}); }
    protected void unclip() { c.popClip(); clips.pop(); }

    protected boolean hover(float x, float y, float w, float h) {
        float[] k = clips.peek();
        if (k != null && (mx < k[0] || my < k[1] || mx >= k[2] || my >= k[3])) return false;
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private void add(float x, float y, float w, float h, String id, Click click, boolean drag) {
        float[] k = clips.peek();
        if (k != null) {
            float x2 = Math.min(x + w, k[2]), y2 = Math.min(y + h, k[3]);
            x = Math.max(x, k[0]); y = Math.max(y, k[1]); w = x2 - x; h = y2 - y;
            if (w <= 0 || h <= 0) return;
        }
        regions.add(new Region(x, y, w, h, id, click, drag));
    }

    protected void hit(float x, float y, float w, float h, Runnable r) {
        add(x, y, w, h, null, (a, b, btn) -> { if (btn == 0) { click(); r.run(); } }, false);
    }
    protected void block(float x, float y, float w, float h) { add(x, y, w, h, null, (a, b, btn) -> { }, false); }
    protected void dragArea(float x, float y, float w, float h, String id, Click click) { add(x, y, w, h, id, click, true); }

    private void click() { if (nx.prefs.sounds.value) nx.platform.clickSound(nx.prefs.volume.f()); }

    public boolean mouseDown(float x, float y, int button) {
        mx = x; my = y;
        boolean wasField = focus != null;
        focus = null;
        capturing = null;
        for (int i = regions.size() - 1; i >= 0; i--) {
            Region r = regions.get(i);
            if (x >= r.x && y >= r.y && x < r.x + r.w && y < r.y + r.h) {
                if (r.drag) dragging = r;
                r.click.at(x, y, button);
                return true;
            }
        }
        return wasField;
    }

    public void mouseDrag(float x, float y) { if (dragging != null) dragging.click.at(x, y, -1); }
    public void mouseUp() { if (dragging != null) { dragging = null; released(); } }
    protected void released() { }

    /** Returns true if the key was used by a keybind capture or a text field. */
    public boolean keyDown(int key) {
        if (capturing != null) {
            capturing.key = key == Keys.ESCAPE || key == Keys.DELETE || key == Keys.BACKSPACE ? -1 : key;
            capturing = null;
            nx.changed();
            return true;
        }
        if (focus != null) {
            StringBuilder b = field(focus);
            if (key == Keys.BACKSPACE && b.length() > 0) b.setLength(b.length() - 1);
            else if (key == Keys.ESCAPE) focus = null;
            else if (key == Keys.ENTER) submit(focus);
            return true;
        }
        return false;
    }

    public void charTyped(int codepoint) {
        if (focus != null && capturing == null && !Character.isISOControl(codepoint) && field(focus).length() < 32)
            field(focus).appendCodePoint(codepoint);
    }

    protected StringBuilder field(String id) { return fields.computeIfAbsent(id, k -> new StringBuilder()); }
    protected void submit(String fieldId) { }

    // ---------------------------------------------------------------- widgets

    protected void card(float x, float y, float w, float h) {
        c.round(x, y, w, h, R, surf[2]);
        c.outline(x, y, w, h, R, surf[4]);
    }

    /** A square on/off switch. */
    protected void toggle(String id, float x, float y, boolean on, Runnable flip) {
        float t = anim("sw:" + id, on ? 1 : 0);
        c.round(x + 1, y + 1, 20, 10, R, Canvas.mix(surf[1] | 0xFF000000, accent, t));
        c.outline(x + 1, y + 1, 20, 10, R, Canvas.mix(0xFF4A4B52, accent, t));
        c.rect(x + 3 + 9 * t, y + 3, 7, 6, Canvas.mix(MUTED, INK, t));
        hit(x - 3, y - 4, 28, 20, () -> { flip.run(); nx.changed(); });
    }

    protected float buttonWidth(String label) { return c.textWidth(label, 8) + 18; }

    protected void button(float x, float y, float w, String label, boolean primary, Runnable r) {
        boolean h = hover(x, y, w, 18);
        c.round(x, y, w, 18, R, primary ? Canvas.mix(accent, 0xFFFFFFFF, h ? 0.15f : 0) : surf[3]);
        if (h && !primary) c.outline(x, y, w, 18, R, Canvas.alpha(accent, 0.6f));
        c.textCentered(c.fit(label, 8, w - 6), x + w / 2, y + 5, 8, primary ? INK : TEXT);
        hit(x, y, w, 18, r);
    }

    protected void textField(String id, float x, float y, float w, String placeholder, float indent) {
        boolean on = id.equals(focus);
        c.round(x, y, w, 20, R, surf[1] | 0xFF000000);
        c.outline(x, y, w, 20, R, on ? accent : surf[4]);
        String v = field(id).toString();
        boolean caret = on && (System.currentTimeMillis() / 500) % 2 == 0;
        if (v.isEmpty() && !on) c.text(c.fit(placeholder, 8, w - indent - 8), x + indent, y + 6, 8, FAINT);
        else c.text(c.fit(v, 8, w - indent - 10) + (caret ? "|" : ""), x + indent, y + 6, 8, TEXT);
        add(x, y, w, 20, null, (a, b, btn) -> focus = id, false);
    }

    protected void slider(String id, float x, float y, float w, double fraction, int fill, Consumer<Float> set) {
        float f = (float) fraction;
        c.rect(x, y + 3.5f, w, 2, surf[3]);
        c.rect(x, y + 3.5f, w * f, 2, fill);
        c.rect(x + (w - 3) * f, y + 0.5f, 3, 8, TEXT);
        dragArea(x - 3, y - 3, w + 6, 15, id, (px, py, btn) -> {
            if (btn <= 0) { set.accept(Math.max(0, Math.min(1, (px - x) / w))); nx.changed(); }
        });
    }

    private String bindLabel(Setting.Bind b) { return capturing == b ? "..." : Keys.name(b.key); }

    /** Draws one setting row and returns its height. */
    protected float settingRow(String owner, Setting s, float x, float y, float w) {
        String id = owner + "." + s.id;
        String label = t(s.name);
        if (s instanceof Setting.Toggle) {
            Setting.Toggle tg = (Setting.Toggle) s;
            c.text(c.fit(label, 8, w - 30), x, y + 4, 8, MUTED);
            toggle(id, x + w - 22, y + 2, tg.value, () -> tg.value = !tg.value);
            return 18;
        }
        if (s instanceof Setting.Slider) {
            Setting.Slider sl = (Setting.Slider) s;
            String v = sl.display();
            c.text(c.fit(label, 8, w - 40), x, y + 2, 8, MUTED);
            c.text(v, x + w - c.textWidth(v, 8), y + 2, 8, TEXT);
            slider(id, x, y + 13, w, sl.fraction(), accent, f -> sl.set(sl.min + f * (sl.max - sl.min)));
            return 26;
        }
        if (s instanceof Setting.Choice) {
            Setting.Choice ch = (Setting.Choice) s;
            c.text(label, x, y + 2, 8, MUTED);
            float cx = x, cy = y + 14;
            for (String o : ch.options) {
                float bw = c.textWidth(o, 8) + 12;
                if (cx + bw > x + w && cx > x) { cx = x; cy += 18; }
                boolean sel = ch.is(o);
                c.round(cx, cy, bw, 15, R, sel ? accent : surf[3]);
                c.text(o, cx + 6, cy + 4, 8, sel ? INK : hover(cx, cy, bw, 15) ? TEXT : MUTED);
                hit(cx, cy, bw, 15, () -> { ch.value = o; nx.changed(); });
                cx += bw + 4;
            }
            return cy + 20 - y;
        }
        if (s instanceof Setting.Tint) {
            Setting.Tint tn = (Setting.Tint) s;
            int theme = nx.prefs.accentColor();
            c.text(label, x, y + 4, 8, MUTED);
            boolean open = id.equals(openPicker);
            c.round(x + w - 22, y + 2, 22, 12, R, tn.resolve(theme));
            c.outline(x + w - 22, y + 2, 22, 12, R, 0x55FFFFFF);
            if (tn.followTheme || tn.rainbow) {
                String th = t(tn.rainbow ? "Rainbow" : "Theme color");
                c.text(th, x + w - 28 - c.textWidth(th, 7), y + 5, 7, FAINT);
            }
            hit(x, y, w, 16, () -> openPicker = open ? null : id);
            if (!open) return 18;
            float sy = y + 20, half = (w - 4) / 2;
            c.round(x, sy, half, 12, R, theme);
            c.textCentered(t("Theme color"), x + half / 2, sy + 3, 6.5f, INK);
            if (tn.followTheme && !tn.rainbow) c.outline(x - 1, sy - 1, half + 2, 14, R, TEXT);
            hit(x, sy, half, 12, () -> { tn.followTheme = true; tn.rainbow = false; nx.changed(); });
            float rx = x + half + 4;
            for (int i = 0; i < 12; i++)
                c.rect(rx + half * i / 12, sy, half / 12, 12, Setting.Tint.rainbowAt(i * 1000L));
            c.textCentered(t("Rainbow"), rx + half / 2, sy + 3, 6.5f, INK);
            if (tn.rainbow) c.outline(rx - 1, sy - 1, half + 2, 14, R, TEXT);
            hit(rx, sy, half, 12, () -> { tn.rainbow = true; tn.followTheme = false; nx.changed(); });
            float sw = (w - 8 * 2) / 9;
            for (int i = 0; i < SWATCHES.length; i++) {
                int rgb = SWATCHES[i];
                float sx = x + (i % 9) * (sw + 2), ry = y + 35 + (i / 9) * 14;
                c.round(sx, ry, sw, 12, R, 0xFF000000 | rgb);
                if (!tn.followTheme && !tn.rainbow && tn.rgb == rgb) c.outline(sx - 1, ry - 1, sw + 2, 14, R, TEXT);
                hit(sx, ry, sw, 12, () -> { tn.use(rgb); nx.changed(); });
            }
            float[] hsb = rgbToHsb(tn.resolve(theme));
            String[] names = {"Hue", "Saturation", "Brightness"};
            for (int i = 0; i < 3; i++) {
                int idx = i;
                float ry = y + 66 + i * 13;
                c.text(names[i], x, ry + 1, 7, FAINT);
                slider(id + ".hsb" + i, x + 46, ry, w - 46, hsb[i], tn.resolve(theme), f -> {
                    float[] cur = rgbToHsb(tn.resolve(theme));
                    cur[idx] = f;
                    // Keep a little saturation and brightness so the hue is not lost on the next frame.
                    tn.use(hsbToRgb(Math.min(cur[0], 0.999f), Math.max(cur[1], 0.02f), Math.max(cur[2], 0.05f)));
                });
            }
            return 108;
        }
        Setting.Bind b = (Setting.Bind) s;
        c.text(c.fit(label, 8, w - 62), x, y + 5, 8, MUTED);
        float bw = Math.max(44, c.textWidth(bindLabel(b), 8) + 12);
        c.round(x + w - bw, y + 1, bw, 15, R, surf[3]);
        if (capturing == b) c.outline(x + w - bw, y + 1, bw, 15, R, accent);
        c.textCentered(bindLabel(b), x + w - bw / 2, y + 5, 8, TEXT);
        hit(x + w - bw, y + 1, bw, 15, () -> capturing = b);
        return 19;
    }

    static int hsbToRgb(float h, float s, float v) {
        float sector = h * 6;
        int i = (int) sector % 6;
        float f = sector - (int) sector, p = v * (1 - s), q = v * (1 - s * f), u = v * (1 - s * (1 - f));
        float[][] sectors = {{v, u, p}, {q, v, p}, {p, v, u}, {p, q, v}, {u, p, v}, {v, p, q}};
        float[] rgb = sectors[i];
        return (Math.round(rgb[0] * 255) << 16) | (Math.round(rgb[1] * 255) << 8) | Math.round(rgb[2] * 255);
    }

    /** RGB to HSB. */
    static float[] rgbToHsb(int argb) {
        float r = ((argb >> 16) & 255) / 255f, g = ((argb >> 8) & 255) / 255f, b = (argb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float h = 0;
        if (d > 0) {
            h = max == r ? (g - b) / d : max == g ? (b - r) / d + 2 : (r - g) / d + 4;
            h /= 6;
            if (h < 0) h++;
        }
        return new float[]{h, max == 0 ? 0 : d / max, max};
    }
}
