package dev.nexora.core.gui;

import dev.nexora.core.*;
import dev.nexora.core.Module;
import dev.nexora.core.hud.HudRenderer;
import java.util.*;

/** The main NEXORA window: a side list of pages, module list with settings beside it, and a status bar. */
public final class NexoraScreen extends Widgets {
    public enum Page {
        HOME("Home", null), COMBAT("Combat", Category.COMBAT), MOVEMENT("Movement", Category.MOVEMENT),
        VISUALS("Visuals", Category.VISUALS), PLAYER("Player", Category.PLAYER), WORLD("World", Category.WORLD),
        HUD("HUD", Category.HUD), CROSSHAIR("Crosshair", Category.CROSSHAIR), BITCOIN("Bitcoin Larp", Category.BITCOIN),
        SKIN("Skin", null), FRIENDS("Friends", null), SETTINGS("Settings", null);
        final String title;
        final Category category;
        Page(String t, Category c) { title = t; category = c; }
        /** Pages that list modules with the chosen one's settings beside them. */
        boolean split() { return category != null && category != Category.CROSSHAIR; }
    }

    /** Side list order. A null starts a new group with the heading that follows it. */
    private static final Object[] RAIL = {Page.HOME, null, "Modules", Page.COMBAT, Page.MOVEMENT, Page.VISUALS,
        Page.PLAYER, Page.WORLD, Page.HUD, null, "Extras", Page.CROSSHAIR, Page.BITCOIN, null, "You", Page.SKIN,
        Page.FRIENDS, Page.SETTINGS};
    private static final float STATUS = 18, HEADER = 32, ROW = 22;

    private final Runnable openEditor;
    private Page page = Page.HOME;
    /** The module whose settings are open on each page. */
    private final Map<Page, String> selected = new EnumMap<>(Page.class);
    private final float[] scroll = new float[Page.values().length];
    private final float[] detailScroll = new float[Page.values().length];
    private float maxScroll, maxDetail, detailLeft = Float.MAX_VALUE;
    private String highlight, reveal;
    private float highlightTime;
    private boolean skinLayer = true;
    private String confirm = "";
    private volatile String status = "";
    private final float[] fpsHistory = new float[60];
    private int fpsCount;
    private float fpsTimer = 1;

    public NexoraScreen(Nexora nx, HudRenderer preview, Runnable openEditor) {
        super(nx);
        this.openEditor = openEditor;
    }

    public Page page() { return page; }
    public boolean isExpanded(String moduleId) {
        Module m = nx.modules.get(moduleId);
        for (Page p : Page.values()) if (p.category == m.category) return moduleId.equals(selected.get(p));
        return false;
    }
    /** True while a keybind capture or text field should receive keys before global shortcuts. */
    public boolean wantsKeys() { return capturing != null || focus != null; }

    public void opened() { animFrom("open", 0); focus = null; capturing = null; fields.remove("search"); }

    public void go(Page p) {
        if (p == page) return;
        page = p;
        confirm = "";
        status = "";
        animFrom("page", 0);
    }

    public void reveal(Module m) {
        for (Page p : Page.values()) if (p.category == m.category) {
            go(p);
            selected.put(p, m.id);
            detailScroll[p.ordinal()] = 0;
        }
        highlight = reveal = m.id;
        highlightTime = 1.6f;
        fields.remove("search");
        focus = null;
    }

    public void scroll(float amount) {
        int i = page.ordinal();
        if (page.split() && mx >= detailLeft) detailScroll[i] = Math.max(0, Math.min(maxDetail, detailScroll[i] - amount * 24));
        else scroll[i] = Math.max(0, Math.min(maxScroll, scroll[i] - amount * 24));
    }

    @Override protected void submit(String id) {
        String v = field(id).toString().trim();
        if (id.equals("friend")) {
            if (nx.config.addFriend(v)) { field(id).setLength(0); status = ""; nx.changed(); }
            else status = "Enter a new 1-16 character Minecraft name";
        } else if (id.equals("profile")) {
            if (nx.config.create(v)) { field(id).setLength(0); status = "Created " + v; }
            else status = "Use a new name: letters, numbers, - or _";
        } else if (id.equals("search")) {
            List<Search.Result> r = Search.find(nx.modules, v, 1);
            if (!r.isEmpty()) reveal(r.get(0).module());
        }
    }

    public void render(Canvas canvas, float sw, float sh, float mouseX, float mouseY, float delta) {
        begin(canvas, mouseX, mouseY, delta);
        sampleFps();
        detailLeft = Float.MAX_VALUE;
        float open = anim("open", 1);
        c.rect(0, 0, sw, sh, Canvas.alpha(0x99000000, open));

        float w = Math.min(sw - 16, 700), h = Math.min(sh - 16, 420);
        float x = (sw - w) / 2, y = (sh - h) / 2 + (1 - open) * 6;
        boolean compact = w < 520;
        float side = compact ? 68 : 112;

        c.rect(x + 3, y + 3, w, h, 0x55000000);
        c.round(x, y, w, h, R, surf[0]);
        rail(x, y, side, h - STATUS, compact);
        c.rect(x + side, y, c.px, h - STATUS, surf[4]);
        statusBar(x, y + h - STATUS, w, compact);
        c.outline(x, y, w, h, R, surf[4]);

        float cx = x + side + 10, cw = w - side - 20;
        float searchW = Math.min(180, cw * 0.5f);
        c.text(c.fit(t(page.title), 12, cw - searchW - 8), cx, y + 10, 12, TEXT);
        textField("search", cx + cw - searchW, y + 6, searchW, t("Search modules and settings"), 18);
        Icons.search(c, cx + cw - searchW + 6, y + 11.5f, MUTED);

        float top = y + HEADER, viewH = h - HEADER - STATUS - 6;
        if (page.split()) split(cx, top, cw, viewH);
        else scrolled(cx, top, cw, viewH);
        highlightTime = Math.max(0, highlightTime - dt);
        searchResults(cx + cw - searchW - Math.min(70, cw - searchW), y + 29, searchW + Math.min(70, cw - searchW));
    }

    private void scrolled(float cx, float top, float cw, float viewH) {
        float p = anim("page", 1);
        int i = page.ordinal();
        clip(cx - 2, top, cw + 4, viewH);
        float start = top + 1 - scroll[i];
        float end;
        switch (page) {
            case HOME: end = home(cx, start, cw); break;
            case CROSSHAIR: end = crosshairPage(cx, start, cw); break;
            case SKIN: end = skinPage(cx, start, cw); break;
            case FRIENDS: end = friendsPage(cx, start, cw); break;
            default: end = settingsPage(cx, start, cw);
        }
        float contentH = end - start + 4;
        unclip();
        maxScroll = Math.max(0, contentH - viewH);
        scroll[i] = Math.min(scroll[i], maxScroll);
        scrollBar(cx + cw + 4, top, viewH, contentH, scroll[i], maxScroll);
        // Fade the incoming page in with a veil in the window colour.
        if (p < 1) c.rect(cx - 2, top, cw + 4, viewH, Canvas.alpha(surf[0], (1 - p) * 0.8f));
    }

    private void scrollBar(float x, float top, float viewH, float contentH, float at, float max) {
        if (max <= 0) return;
        float bar = Math.max(20, viewH * viewH / contentH);
        c.rect(x, top + (viewH - bar) * at / max, 2, bar, 0x55FFFFFF);
    }

    /** The live numbers, visible from every page. Items that do not fit are left out. */
    private void statusBar(float x, float y, float w, boolean compact) {
        c.rect(x, y, w, STATUS, surf[1]);
        c.rect(x, y, w, c.px, surf[4]);
        int ping = nx.platform.ping();
        String[][] items = {
            {"FPS", Integer.toString(nx.platform.fps())},
            {t("Ping"), ping < 0 ? "--" : ping + " ms"},
            {t("Modules"), nx.modules.enabledCount() + " / " + nx.modules.all().size()},
            {t("Profile"), nx.config.profile()},
            {t("Session"), PlayStats.format(nx.config.stats.sessionSeconds())},
        };
        float at = x + 8;
        for (String[] item : items) {
            float label = c.textWidth(item[0], 7), value = c.textWidth(item[1], 7);
            if (at + label + value + 4 > x + w - 8) break;
            c.text(item[0], at, y + 6, 7, FAINT);
            c.text(item[1], at + label + 4, y + 6, 7, TEXT);
            at += label + value + 18;
        }
        String hint = Keys.name(nx.prefs.guiKey.key) + " " + t("closes");
        float hw = c.textWidth(hint, 7);
        if (!compact && at + hw < x + w - 8) c.text(hint, x + w - 8 - hw, y + 6, 7, FAINT);
    }

    private void sampleFps() {
        fpsTimer += dt;
        if (fpsTimer >= 0.5f) {
            fpsTimer = 0;
            System.arraycopy(fpsHistory, 1, fpsHistory, 0, fpsHistory.length - 1);
            fpsHistory[fpsHistory.length - 1] = nx.platform.fps();
            fpsCount = Math.min(fpsHistory.length, fpsCount + 1);
        }
    }

    private void rail(float x, float y, float w, float h, boolean compact) {
        c.rect(x, y, w, h, surf[1]);
        Logo.bolt(c, x + 9, y + 9, 8, 13, accent);
        c.text("NEXORA", x + 21, y + 11, compact ? 9 : 11, TEXT);

        // Short windows drop the group headings and the player row to fit every page.
        boolean roomy = h >= 300;
        float top = y + (roomy ? 34 : 28), bottom = y + h - (roomy ? 26 : 2);
        float units = Page.values().length + (roomy ? 3 * 0.8f : 0);
        float rowH = Math.min(21, (bottom - top) / units);
        float at = top;
        for (Object entry : RAIL) {
            if (entry == null) continue;
            if (entry instanceof String) {
                if (roomy) {
                    c.text(t((String) entry).toUpperCase(Locale.ROOT), x + 9, at + rowH * 0.8f - 9, 6, FAINT);
                    at += rowH * 0.8f;
                }
                continue;
            }
            Page p = (Page) entry;
            boolean sel = p == page, hov = hover(x, at, w, rowH);
            if (sel || hov) c.rect(x, at, w, rowH, sel ? surf[3] : 0x0EFFFFFF);
            if (sel) c.rect(x, at, 2, rowH, accent);
            float size = Math.min(8.5f, rowH - 3);
            c.text(c.fit(t(p.title), size, w - (compact ? 10 : 26)), x + 9, at + (rowH - size) / 2, size,
                    sel || hov ? TEXT : MUTED);
            if (!compact && p.split()) {
                long on = nx.modules.in(p.category).stream().filter(m -> m.enabled).count();
                String count = Long.toString(on);
                if (on > 0) c.text(count, x + w - 8 - c.textWidth(count, 7), at + (rowH - 7) / 2, 7, sel ? accent : FAINT);
            }
            hit(x, at, w, rowH, () -> go(p));
            at += rowH;
        }
        if (roomy) {
            c.rect(x, bottom, w, c.px, surf[4]);
            avatar(nx.platform.username(), x + 8, bottom + 6, 14);
            c.text(c.fit(nx.platform.username(), 7.5f, w - 32), x + 27, bottom + 9.5f, 7.5f, TEXT);
            hit(x, bottom, w, 26, () -> go(Page.SKIN));
        }
    }

    private void avatar(String name, float x, float y, float s) {
        if (!c.head(name, x, y, s)) {
            c.round(x, y, s, s, R, surf[3]);
            c.textCentered(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT), x + s / 2, y + s / 2 - s * 0.28f, s * 0.55f, TEXT);
        }
    }

    private void searchResults(float x, float y, float w) {
        String q = field("search").toString();
        if (q.trim().isEmpty()) return;
        List<Search.Result> results = Search.find(nx.modules, q, 7);
        float h = Math.max(1, results.size()) * 24 + 8;
        c.rect(x + 3, y + 3, w, h, 0x66000000);
        c.round(x, y, w, h, R, surf[1] | 0xFF000000);
        c.outline(x, y, w, h, R, surf[4]);
        block(x, y, w, h);
        if (results.isEmpty()) { c.text(t("No results"), x + 10, y + 12, 8, MUTED); return; }
        float ry = y + 4;
        for (Search.Result r : results) {
            if (hover(x + 4, ry, w - 8, 23)) c.rect(x + 4, ry, w - 8, 23, surf[3]);
            String title = r.setting() == null ? r.module().name : r.module().name + "  ›  " + r.setting().name;
            c.text(c.fit(title, 8, w - 80), x + 10, ry + 3, 8, TEXT);
            c.text(c.fit(r.module().description, 7, w - 80), x + 10, ry + 13, 7, MUTED);
            String cat = t(titleOf(r.module().category));
            c.text(cat, x + w - 10 - c.textWidth(cat, 7), ry + 8, 7, accent);
            hit(x + 4, ry, w - 8, 23, () -> reveal(r.module()));
            ry += 24;
        }
    }

    private static String titleOf(Category k) {
        for (Page p : Page.values()) if (p.category == k) return p.title;
        return k.name();
    }

    // ---------------------------------------------------------------- module pages

    /** The module list on the left and the chosen module's settings on the right. */
    private void split(float x, float y, float w, float h) {
        if (page == Page.HUD) {
            button(x, y, buttonWidth(t("Edit HUD")), t("Edit HUD"), true, openEditor);
            y += 24; h -= 24;
        } else if (page == Page.BITCOIN) {
            float used = larpBar(x, y, w);
            y += used; h -= used;
        }
        List<Module> list = nx.modules.in(page.category);
        String id = selected.get(page);
        Module chosen = list.get(0);
        for (Module m : list) if (m.id.equals(id)) chosen = m;
        selected.put(page, chosen.id);
        float p = anim("page", 1);
        float listW = Math.min(190, Math.max(86, w * 0.4f));
        moduleList(list, chosen, x, y, listW, h);
        detailLeft = x + listW + 8;
        detail(chosen, detailLeft, y, w - listW - 8, h);
        if (p < 1) c.rect(x - 2, y, w + 4, h, Canvas.alpha(surf[0], (1 - p) * 0.8f));
    }

    private float larpBar(float x, float y, float w) {
        List<Module> list = nx.modules.in(Category.BITCOIN);
        float all = buttonWidth(t("All on")), none = buttonWidth(t("All off")), edit = buttonWidth(t("Edit HUD"));
        button(x, y, all, t("All on"), true, () -> { list.forEach(m -> m.enabled = true); nx.changed(); });
        button(x + all + 4, y, none, t("All off"), false, () -> { list.forEach(m -> m.enabled = false); nx.changed(); });
        button(x + all + none + 8, y, edit, t("Edit HUD"), false, openEditor);
        String note = t("Pretend only: no real money, market or mining");
        float left = x + all + none + edit + 16;
        // On narrow windows the note moves to its own line instead of being cut off.
        if (c.textWidth(note, 7) <= x + w - left) {
            c.text(note, left, y + 6, 7, MUTED);
            return 24;
        }
        c.text(c.fit(note, 7, w), x, y + 23, 7, MUTED);
        return 34;
    }

    private void moduleList(List<Module> list, Module chosen, float x, float y, float w, float h) {
        card(x, y, w, h);
        int pi = page.ordinal();
        float contentH = list.size() * ROW + 2;
        maxScroll = Math.max(0, contentH - h);
        if (reveal != null) {
            for (int i = 0; i < list.size(); i++)
                if (list.get(i).id.equals(reveal)) scroll[pi] = Math.max(0, i * ROW - h / 2);
            reveal = null;
        }
        scroll[pi] = Math.min(scroll[pi], maxScroll);
        clip(x, y + 1, w, h - 2);
        float ry = y + 1 - scroll[pi];
        for (Module m : list) {
            boolean sel = m == chosen, hov = hover(x, ry, w, ROW);
            if (sel || hov) c.rect(x + 1, ry, w - 2, ROW, sel ? surf[3] : 0x0EFFFFFF);
            if (sel) c.rect(x + 1, ry, 2, ROW, accent);
            if (m.id.equals(highlight) && highlightTime > 0)
                c.outline(x + 2, ry + 1, w - 4, ROW - 2, R, Canvas.alpha(accent, Math.min(1, highlightTime)));
            c.text(c.fit(m.name, 8.5f, w - 40), x + 10, ry + 7, 8.5f, m.enabled || sel ? TEXT : MUTED);
            hit(x, ry, w, ROW, () -> { selected.put(page, m.id); detailScroll[pi] = 0; });
            toggle(m.id, x + w - 28, ry + 5, m.enabled, () -> m.enabled = !m.enabled);
            ry += ROW;
        }
        unclip();
        scrollBar(x + w - 3, y, h, contentH, scroll[pi], maxScroll);
    }

    private void detail(Module m, float x, float y, float w, float h) {
        card(x, y, w, h);
        int pi = page.ordinal();
        clip(x, y + 1, w, h - 2);
        float start = y + 10 - detailScroll[pi], sy = start;
        c.text(c.fit(m.name, 11, w - 20), x + 10, sy, 11, TEXT);
        sy += 17;
        for (String line : wrap(describe(m), 7.5f, w - 20)) {
            c.text(line, x + 10, sy, 7.5f, MUTED);
            sy += 10;
        }
        sy += 4;
        String state = t(m.enabled ? "Enabled" : "Disabled");
        button(x + 10, sy, Math.max(64, buttonWidth(state)), state, m.enabled, () -> { m.enabled = !m.enabled; nx.changed(); });
        sy += 26;
        c.rect(x + 10, sy, w - 20, c.px, surf[4]);
        sy += 7;
        for (Setting s : m.settings) if (s.isVisible()) sy += settingRow(m.id, s, x + 10, sy, w - 20) + 4;
        sy += settingRow(m.id, m.bind, x + 10, sy, w - 20) + 4;
        unclip();
        float contentH = sy - start + 14;
        maxDetail = Math.max(0, contentH - h);
        detailScroll[pi] = Math.min(detailScroll[pi], maxDetail);
        scrollBar(x + w - 3, y, h, contentH, detailScroll[pi], maxDetail);
    }

    /** Breaks text into lines no wider than the space available. */
    private List<String> wrap(String text, float size, float width) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            String longer = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && c.textWidth(longer, size) > width) {
                lines.add(line);
                line = word;
            } else line = longer;
        }
        if (!line.isEmpty()) lines.add(c.fit(line, size, width));
        return lines;
    }

    /** FPS Boost reports what it has actually changed, so it is clear whether it did anything. */
    private String describe(Module m) {
        if (m.id.equals("fog") && m.enabled && nx.platform.inWorld() && !nx.fogHooked)
            return t("Not working: the game's fog hook did not connect");
        if (!m.id.equals("fps_boost") || !m.enabled) return m.description;
        return nx.videoChanges == 0 ? t("Nothing to lower: already at these values")
                : t("Video settings changed") + ": " + nx.videoChanges;
    }

    // ---------------------------------------------------------------- crosshair

    /** Heights of panels measured on the previous frame. */
    private final Map<String, Float> measured = new HashMap<>();
    private boolean mirror = true;
    private boolean paintValue;
    private int lastCellX = -1, lastCellY = -1;

    private float crosshairPage(float x, float y, float w) {
        reveal = null;
        Module m = nx.modules.get("crosshair");
        card(x, y, w, 34);
        c.text(c.fit(t("Use my crosshair"), 9.5f, w - 50), x + 10, y + 7, 9.5f, TEXT);
        c.text(c.fit(m.description, 7.2f, w - 50), x + 10, y + 21, 7.2f, MUTED);
        toggle("crosshair", x + w - 32, y + 11, m.enabled, () -> m.enabled = !m.enabled);
        y += 42;

        // The drawing grid sits on the left so it is visible without scrolling.
        boolean two = w >= 360;
        float editorW = two ? Math.min(210, w * 0.42f) : w;
        float left = editor(m, x, y, editorW);
        float rx = two ? x + editorW + 8 : x, rw = two ? w - editorW - 8 : w;
        float picked = gallery(m, rx, two ? y : left + 8, rw);
        float right = crosshairOptions(m, rx, picked + 8, rw);
        return Math.max(left, right);
    }

    private float gallery(Module m, float x, float y, float w) {
        String[] names = Crosshairs.names();
        int cols = Math.max(3, (int) ((w - 12) / 48));
        float tw = (w - 12) / cols, th = 44;
        float h = 12 + (names.length + cols - 1) / cols * th;
        card(x, y, w, h);
        Setting.Choice style = (Setting.Choice) m.setting("style");
        for (int i = 0; i < names.length; i++) {
            String name = names[i];
            float bx = x + 6 + (i % cols) * tw, by = y + 6 + (i / cols) * th;
            boolean sel = style.is(name);
            c.round(bx + 2, by + 2, tw - 4, th - 4, R, sel || hover(bx, by, tw, th) ? surf[3] : surf[1] | 0xFF000000);
            if (sel) c.outline(bx + 2, by + 2, tw - 4, th - 4, R, accent);
            Setting.Pixels p = Crosshairs.pixels(m, name);
            if (p.isEmpty()) c.textCentered("+", bx + tw / 2, by + 8, 14, FAINT);
            else CrosshairArt.draw(c, p, bx + tw / 2, by + 17, 1.6f, 0xFFFFFFFF, 1, false);
            c.textCentered(c.fit(name, 5.8f, tw - 7), bx + tw / 2, by + 32, 5.8f, sel ? TEXT : MUTED);
            hit(bx + 2, by + 2, tw - 4, th - 4, () -> { style.value = name; nx.changed(); });
        }
        return y + h;
    }

    private float editor(Module m, float x, float y, float w) {
        String name = m.pick("style");
        int slot = Crosshairs.slot(name);
        Setting.Pixels p = Crosshairs.pixels(m, name);
        int n = Crosshairs.SIZE;
        float cell = (float) Math.floor(Math.min(w - 20, 165) / n / c.px) * c.px;
        float grid = cell * n, gx = x + (w - grid) / 2, gy = y + 26;
        float h = grid + 80;
        card(x, y, w, h);
        c.text(c.fit(slot > 0 ? t("Draw your crosshair") : name, 9.5f, w - 20), x + 10, y + 10, 9.5f, TEXT);
        c.rect(gx, gy, grid, grid, 0xFF090B10);
        for (int cy = 0; cy < n; cy++) for (int cx = 0; cx < n; cx++) {
            float px = gx + cx * cell, py = gy + cy * cell;
            boolean centre = cx == n / 2 || cy == n / 2;
            int empty = centre ? 0xFF1C2130 : 0xFF141824;
            c.rect(px + c.px, py + c.px, cell - 2 * c.px, cell - 2 * c.px, p.get(cx, cy) ? 0xFFF4F5FA : empty);
        }
        float by = gy + grid + 8;
        if (slot > 0) {
            dragArea(gx, gy, grid, grid, "xhair-grid", (px, py, btn) -> paint(p,
                    Math.max(0, Math.min(n - 1, (int) ((px - gx) / cell))),
                    Math.max(0, Math.min(n - 1, (int) ((py - gy) / cell))), btn));
            c.text(t("Mirror drawing"), x + 10, by + 5, 8, MUTED);
            toggle("mirror", x + w - 32, by + 3, mirror, () -> mirror = !mirror);
            boolean sure = confirm.equals("clear:" + name);
            button(x + 10, by + 24, w - 20, t(sure ? "Confirm?" : "Clear drawing"), false, () -> {
                if (sure) { p.reset(); confirm = ""; nx.changed(); } else confirm = "clear:" + name;
            });
        } else {
            c.text(c.fit(t("Copy this into your own slot to edit it:"), 7.2f, w - 20), x + 10, by + 4, 7.2f, MUTED);
            float third = (w - 28) / 3;
            for (int i = 1; i <= Crosshairs.CUSTOM_SLOTS; i++) {
                Setting.Pixels target = (Setting.Pixels) m.setting("custom" + i);
                String key = "copy:" + i;
                boolean sure = confirm.equals(key);
                int index = i;
                button(x + 10 + (i - 1) * (third + 4), by + 20, third, sure ? t("Replace?") : t("Slot") + " " + i, false, () -> {
                    if (!sure && !target.isEmpty()) { confirm = key; return; }
                    target.copyFrom(p);
                    ((Setting.Choice) m.setting("style")).value = "Custom " + index;
                    confirm = "";
                    nx.changed();
                });
            }
        }
        return y + h;
    }

    /** Left button draws (or erases if the first cell was filled); right button erases. */
    private void paint(Setting.Pixels p, int x, int y, int button) {
        if (button >= 0) {
            paintValue = button == 0 && !p.get(x, y);
            lastCellX = x; lastCellY = y;
        }
        // Fill the cells between mouse samples so quick strokes have no holes.
        int steps = Math.max(1, Math.max(Math.abs(x - lastCellX), Math.abs(y - lastCellY)));
        for (int i = 0; i <= steps; i++) {
            int px = Math.round(lastCellX + (x - lastCellX) * i / (float) steps);
            int py = Math.round(lastCellY + (y - lastCellY) * i / (float) steps);
            int far = p.size - 1;
            p.set(px, py, paintValue);
            if (mirror) {
                p.set(far - px, py, paintValue);
                p.set(px, far - py, paintValue);
                p.set(far - px, far - py, paintValue);
            }
        }
        lastCellX = x; lastCellY = y;
        nx.changed();
    }

    private float crosshairOptions(Module m, float x, float y, float w) {
        float h = measured.getOrDefault("xhair", 220f);
        card(x, y, w, h);
        c.text(t("Preview"), x + 10, y + 10, 9.5f, TEXT);
        Setting.Pixels p = Crosshairs.pixels(m, m.pick("style"));
        int[] backdrops = {0xFF0B0D14, 0xFF86ADE0, 0xFF5E7A3C};
        float pw = (w - 28) / 3;
        for (int i = 0; i < 3; i++) {
            float px = x + 10 + i * (pw + 4);
            c.round(px, y + 26, pw, 46, R, backdrops[i]);
            // Shown at true in-game size.
            CrosshairArt.draw(c, p, px + pw / 2, y + 49, (float) m.num("scale") * c.px,
                    m.color("color", nx.prefs.accentColor()), (float) m.num("opacity"), m.on("outline"));
        }
        float sy = y + 82;
        for (Setting s : m.settings)
            if (s.isVisible() && !s.id.equals("style")) sy += settingRow(m.id, s, x + 10, sy, w - 20) + 3;
        sy += settingRow(m.id, m.bind, x + 10, sy, w - 20) + 3;
        measured.put("xhair", sy - y + 6);
        return y + sy - y + 6;
    }

    // ---------------------------------------------------------------- home

    private float home(float x, float y, float w) {
        fpsPanel(x, y, w, 70);
        y += 78;
        boolean two = w >= 330;
        float rightW = two ? Math.min(240, w * 0.46f) : w;
        float leftW = two ? w - rightW - 8 : w;
        float left = activeList(x, y, leftW);
        float rx = two ? x + leftW + 8 : x;
        float ry = two ? y : left + 8;
        ry = sessionPanel(rx, ry, rightW) + 8;
        return Math.max(left, shortcuts(rx, ry, rightW));
    }

    private void fpsPanel(float x, float y, float w, float h) {
        card(x, y, w, h);
        c.text("FPS", x + 10, y + 8, 7.5f, MUTED);
        c.text(Integer.toString(nx.platform.fps()), x + 10, y + 18, 24, TEXT);
        int from = fpsHistory.length - fpsCount;
        float lo = Float.MAX_VALUE, hi = 0, sum = 0;
        for (int i = from; i < fpsHistory.length; i++) {
            lo = Math.min(lo, fpsHistory[i]);
            hi = Math.max(hi, fpsHistory[i]);
            sum += fpsHistory[i];
        }
        if (fpsCount > 0) c.text(c.fit(t("Low") + " " + Math.round(lo) + "   " + t("Average") + " " + Math.round(sum / fpsCount)
                + "   " + t("High") + " " + Math.round(hi), 7, w * 0.38f), x + 10, y + 52, 7, MUTED);
        // One bar per half second, measured from zero so a drop looks as big as it is.
        float gx = x + w * 0.42f, gw = w * 0.58f - 10, gy = y + 10, gh = h - 20;
        float step = gw / fpsHistory.length, top = Math.max(60, hi * 1.1f);
        for (int i = from; i < fpsHistory.length; i++) {
            float bar = Math.max(c.px, gh * fpsHistory[i] / top);
            c.rect(gx + i * step, gy + gh - bar, step * 0.7f, bar,
                    i == fpsHistory.length - 1 ? accent : Canvas.alpha(accent, 0.38f));
        }
        c.rect(gx, gy + gh, gw, c.px, surf[4]);
    }

    private void stat(String k, String v, float x, float y, float w) {
        c.text(k, x, y, 7.5f, MUTED);
        String shown = c.fit(v, 7.5f, w - c.textWidth(k, 7.5f) - 6);
        c.text(shown, x + w - c.textWidth(shown, 7.5f), y, 7.5f, TEXT);
    }

    private float sessionPanel(float x, float y, float w) {
        float h = 82;
        card(x, y, w, h);
        PlayStats s = nx.config.stats;
        stat(t("Player"), nx.platform.username(), x + 10, y + 9, w - 20);
        stat(t("Session"), PlayStats.format(s.sessionSeconds()), x + 10, y + 24, w - 20);
        stat(t("Today"), PlayStats.format(s.todaySeconds()), x + 10, y + 39, w - 20);
        stat(t("Streak"), s.streak() + " " + t(s.streak() == 1 ? "day" : "days"), x + 10, y + 54, w - 20);
        stat(t("Connection"), nx.platform.session(), x + 10, y + 69, w - 20);
        return y + h;
    }

    private float shortcuts(float x, float y, float w) {
        float h = 82;
        card(x, y, w, h);
        long hud = nx.modules.hud().stream().filter(e -> e.enabled).count();
        long online = nx.config.friends.stream().filter(nx.platform::isOnline).count();
        shortcut(x, y + 8, w, t("Profile") + ": " + nx.config.profile(), t("Manage profiles"), () -> go(Page.SETTINGS));
        shortcut(x, y + 32, w, nx.config.friends.isEmpty() ? t("No friends added")
                : t("Friends") + ": " + online + " / " + nx.config.friends.size(), t("View friends"), () -> go(Page.FRIENDS));
        shortcut(x, y + 56, w, "HUD: " + hud + " " + t("elements enabled"), t("Customize"), openEditor);
        return y + h;
    }

    private void shortcut(float x, float y, float w, String label, String action, Runnable run) {
        float bw = Math.min(w * 0.5f, Math.max(58, buttonWidth(action)));
        c.text(c.fit(label, 7.5f, w - bw - 24), x + 10, y + 5.5f, 7.5f, TEXT);
        button(x + w - bw - 8, y, bw, action, false, run);
    }

    private float activeList(float x, float y, float w) {
        List<Module> on = nx.modules.all().stream().filter(m -> m.enabled).collect(java.util.stream.Collectors.toList());
        float h = Math.max(172, 28 + Math.max(1, on.size()) * 18);
        card(x, y, w, h);
        c.text(t("Active modules"), x + 10, y + 9, 8.5f, TEXT);
        float ry = y + 25;
        if (on.isEmpty()) c.text(t("No modules enabled"), x + 10, ry + 4, 7.5f, FAINT);
        for (Module m : on) {
            if (hover(x + 1, ry, w - 2, 18)) c.rect(x + 1, ry, w - 2, 18, surf[3]);
            c.text(c.fit(m.name, 8, w * 0.52f), x + 10, ry + 5, 8, TEXT);
            c.text(c.fit(t(titleOf(m.category)), 7, w * 0.25f), x + w * 0.62f, ry + 5.5f, 7, FAINT);
            // Clicking the row opens the module's settings; the switch turns it off.
            hit(x + 1, ry, w - 2, 18, () -> reveal(m));
            toggle("home:" + m.id, x + w - 28, ry + 3, m.enabled, () -> m.enabled = !m.enabled);
            ry += 18;
        }
        return y + h;
    }

    // ---------------------------------------------------------------- skin, friends, settings

    private float skinPage(float x, float y, float w) {
        float pw = Math.min(170, w * 0.42f), ph = 250;
        card(x, y, pw, ph);
        float pixel = 6.4f;
        c.skin(x + pw / 2 - 8 * pixel, y + (ph - 32 * pixel) / 2, pixel, skinLayer);
        float rx = x + pw + 8, rw = w - pw - 8;
        card(rx, y, rw, 108);
        c.text(c.fit(nx.platform.username(), 12, rw - 20), rx + 10, y + 12, 12, TEXT);
        c.text(c.fit(nx.platform.session(), 7.5f, rw - 20), rx + 10, y + 30, 7.5f, MUTED);
        c.text(t("Outer skin layer"), rx + 10, y + 54, 8, MUTED);
        toggle("skinLayer", rx + rw - 32, y + 52, skinLayer, () -> skinLayer = !skinLayer);
        button(rx + 10, y + 78, Math.min(120, rw - 20), t("Copy username"), false, () -> { nx.platform.copy(nx.platform.username()); status = "Copied"; });
        c.text(status, rx + 10, y + 116, 7.5f, GOOD);
        return y + ph;
    }

    private float friendsPage(float x, float y, float w) {
        float bw = Math.max(50, buttonWidth(t("Add")));
        textField("friend", x, y, w - bw - 6, t("Player name"), 8);
        button(x + w - bw, y + 1, bw, t("Add"), true, () -> submit("friend"));
        c.text(status, x, y + 25, 7.5f, 0xFFFF8A95);
        float ry = y + 38;
        for (String f : new ArrayList<>(nx.config.friends)) {
            card(x, ry, w, 34);
            avatar(f, x + 7, ry + 7, 20);
            boolean on = nx.platform.isOnline(f);
            c.text(f, x + 35, ry + 7, 9, TEXT);
            c.round(x + 35, ry + 22, 4, 4, 2, on ? GOOD : FAINT);
            c.text(t(on ? "On this server" : "Not on this server"), x + 43, ry + 20, 7, MUTED);
            float rb = Math.max(52, buttonWidth(t("Remove")));
            button(x + w - rb - 8, ry + 8, rb, t("Remove"), false, () -> { nx.config.friends.remove(f); nx.changed(); });
            ry += 40;
        }
        if (nx.config.friends.isEmpty()) c.text(t("No friends added"), x, ry + 4, 8, FAINT);
        return ry + 10;
    }

    private float section(String title, List<Setting> list, float x, float y, float w) {
        float h = measured.getOrDefault("sec:" + title, 60f);
        card(x, y, w, h);
        c.text(t(title), x + 10, y + 10, 9.5f, TEXT);
        float sy = y + 28;
        for (Setting s : list) sy += settingRow("pref", s, x + 10, sy, w - 20) + 4;
        measured.put("sec:" + title, sy - y + 4);
        return y + sy - y + 12;
    }

    private float settingsPage(float x, float y, float w) {
        int cols = w >= 380 ? 2 : 1;
        float cw = cols == 2 ? (w - 8) / 2 : w;
        Preferences p = nx.prefs;
        List<Setting> look = new ArrayList<>(Arrays.asList(p.language, p.menuColor, p.accent, p.theme, p.uiScale));
        if (nx.platform.supportsBlur()) look.add(p.blur);
        float left = section("Appearance", look, x, y, cw);
        left = section("Sound", Arrays.asList(p.sounds, p.volume), x, left, cw);
        float rx = cols == 2 ? x + cw + 8 : x;
        float right = section("Controls", Arrays.asList(p.guiKey, p.editorKey, p.hideOnF3), rx, cols == 2 ? y : left, cw);
        right = configSection(rx, right, cw);
        // Every module keybind in one place.
        float h = 28 + nx.modules.all().size() * 22;
        card(rx, right, cw, h);
        c.text(t("Module keybinds"), rx + 10, right + 10, 9.5f, TEXT);
        float by = right + 26;
        for (Module m : nx.modules.all()) {
            c.text(m.name, rx + 10, by + 5, 8, MUTED);
            float bw = 60;
            String label = capturing == m.bind ? "..." : Keys.name(m.bind.key);
            c.round(rx + cw - bw - 10, by + 1, bw, 16, R, surf[3]);
            if (capturing == m.bind) c.outline(rx + cw - bw - 10, by + 1, bw, 16, R, accent);
            c.textCentered(label, rx + cw - bw / 2 - 10, by + 5, 8, TEXT);
            hit(rx + cw - bw - 10, by + 1, bw, 16, () -> capturing = m.bind);
            by += 22;
        }
        
        return Math.max(left, right + h);
    }

    private float configSection(float x, float y, float w) {
        List<String> profiles = nx.config.profiles();
        float h = 150 + profiles.size() * 22 + folderLines(w) * 9;
        card(x, y, w, h);
        c.text(t("Configuration"), x + 10, y + 10, 9.5f, TEXT);
        float third = (w - 28) / 3;
        button(x + 10, y + 26, third, t("Save"), true, () -> { nx.config.save(); status = "Saved " + nx.config.profile(); });
        button(x + 14 + third, y + 26, third, t("Reload"), false, () -> { nx.config.reload(); status = "Reloaded from disk"; });
        boolean sure = confirm.equals("reset");
        button(x + 18 + 2 * third, y + 26, third, t(sure ? "Confirm?" : "Reset all"), false, () -> {
            if (sure) { nx.config.resetSettings(); confirm = ""; status = "Settings reset"; } else confirm = "reset";
        });
        float ry = y + 50;
        for (String name : profiles) {
            boolean active = name.equals(nx.config.profile());
            c.round(x + 10, ry, w - 20, 19, R, surf[3]);
            if (active) c.rect(x + 10, ry, 2, 19, accent);
            c.text(c.fit(name, 8, w - 130), x + 18, ry + 6, 8, TEXT);
            if (active) c.text(t("Active"), x + w - 18 - c.textWidth(t("Active"), 7.5f), ry + 6, 7.5f, accent);
            else {
                button(x + w - 108, ry + 0.5f, 46, t("Load"), false, () -> { nx.config.switchTo(name); status = "Loaded " + name; });
                boolean del = confirm.equals("del:" + name);
                button(x + w - 58, ry + 0.5f, 46, del ? "OK?" : t("Delete"), false, () -> {
                    if (del) { nx.config.delete(name); confirm = ""; } else confirm = "del:" + name;
                });
            }
            ry += 22;
        }
        float cb = 52;
        textField("profile", x + 10, ry + 4, w - cb - 26, t("New profile name"), 8);
        button(x + w - cb - 10, ry + 5, cb, t("Create"), false, () -> submit("profile"));
        c.text(c.fit(status, 7.5f, w - 20), x + 10, ry + 32, 7.5f, GOOD);
        // Where everything is saved, shown in full so it can be found without guessing.
        float fy = ry + 46;
        c.text(t("Saved in"), x + 10, fy, 7.5f, MUTED);
        List<String> lines = pathLines(nx.config.folderPath(), w - 28);
        float boxH = 8 + lines.size() * 9;
        c.round(x + 10, fy + 12, w - 20, boxH, R, surf[1] | 0xFF000000);
        c.outline(x + 10, fy + 12, w - 20, boxH, R, surf[4]);
        for (int i = 0; i < lines.size(); i++) c.text(lines.get(i), x + 15, fy + 16 + i * 9, 7.5f, TEXT);
        float by = fy + 18 + boxH;
        float half = (w - 28) / 2;
        button(x + 10, by, half, t("Open config folder"), false, () -> {
            status = "Opening the folder...";
            nx.config.openFolder(problem -> status = problem.isEmpty() ? "Opened the config folder" : problem);
        });
        button(x + 18 + half, by, half, t("Copy path"), false, () -> { nx.platform.copy(nx.config.folderPath()); status = "Copied the path"; });
        return y + h + 8;
    }

    private int folderLines(float w) { return pathLines(nx.config.folderPath(), w - 28).size(); }

    /** Breaks a path into rows that fit, at any character, since paths have no spaces to wrap at. */
    private List<String> pathLines(String path, float width) {
        List<String> rows = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        for (int i = 0; i < path.length(); i++) {
            row.append(path.charAt(i));
            if (c.textWidth(row.toString(), 7.5f) > width && row.length() > 1) {
                char last = row.charAt(row.length() - 1);
                row.setLength(row.length() - 1);
                rows.add(row.toString());
                row.setLength(0);
                row.append(last);
            }
        }
        if (row.length() > 0 || rows.isEmpty()) rows.add(row.toString());
        return rows;
    }
}
