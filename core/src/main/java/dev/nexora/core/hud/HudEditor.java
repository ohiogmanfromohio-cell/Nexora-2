package dev.nexora.core.hud;

import dev.nexora.core.*;
import dev.nexora.core.gui.Canvas;
import dev.nexora.core.gui.Widgets;

/** Drag to move, drag the corner handle to resize, arrow keys to nudge. All changes auto-save. */
public final class HudEditor extends Widgets {
    private final HudRenderer hud;
    private final Runnable done;
    private HudElement selected;
    private float grabX, grabY, startScale, startW, screenW, screenH, panelScroll, panelMax;
    private boolean panelLeft;

    public HudEditor(Nexora nx, HudRenderer hud, Runnable done) {
        super(nx);
        this.hud = hud;
        this.done = done;
    }

    public HudElement selected() { return selected; }
    public boolean wantsKeys() { return capturing != null; }
    public void scroll(float amount) { panelScroll = Math.max(0, Math.min(panelMax, panelScroll - amount * 20)); }

    public void render(Canvas canvas, float sw, float sh, float mouseX, float mouseY, float delta, long now) {
        begin(canvas, mouseX, mouseY, delta);
        screenW = sw; screenH = sh;
        c.rect(0, 0, sw, sh, 0x66030408);
        c.rect(sw / 2, 0, c.px, sh, 0x1AFFFFFF);
        c.rect(0, sh / 2, sw, c.px, 0x1AFFFFFF);
        hud.editing = true;
        hud.render(c, sw, sh, delta, now);
        hud.editing = false;
        for (HudElement e : hud.elements()) {
            if (!e.enabled) continue;
            boolean sel = e == selected;
            float x = e.lastX - 2, y = e.lastY - 2, w = e.lastW + 4, h = e.lastH + 4;
            c.outline(x, y, w, h, 6, sel ? accent : 0x77FFFFFF);
            if (sel) c.text(e.name, x, y > 12 ? y - 10 : y + h + 3, 7.5f, accent);
            dragArea(x, y, w, h, "move:" + e.id, (px, py, btn) -> {
                if (btn == 0) { selected = e; panelScroll = 0; grabX = px - e.lastX; grabY = py - e.lastY; }
                else if (btn == -1) { move(e, px - grabX, py - grabY); }
            });
        }
        if (selected != null && selected.enabled) {
            HudElement e = selected;
            float hx = e.lastX + e.lastW - 2, hy = e.lastY + e.lastH - 2;
            c.round(hx, hy, 8, 8, 2, accent);
            dragArea(hx - 3, hy - 3, 14, 14, "resize", (px, py, btn) -> {
                if (btn == 0) { grabX = px; startScale = e.scale.f(); startW = e.lastW; }
                else if (btn == -1 && startW > 0) { e.scale.set(startScale * (startW + px - grabX) / startW); nx.changed(); }
            });
        }
        panel(sw, sh);
    }

    private void move(HudElement e, float x, float y) {
        float freeW = Math.max(1, screenW - e.lastW), freeH = Math.max(1, screenH - e.lastH);
        // Snap to edges and centre lines.
        if (Math.abs(x) < 5) x = 0;
        if (Math.abs(x - freeW) < 5) x = freeW;
        if (Math.abs(x - freeW / 2) < 5) x = freeW / 2;
        if (Math.abs(y) < 5) y = 0;
        if (Math.abs(y - freeH) < 5) y = freeH;
        if (Math.abs(y - freeH / 2) < 5) y = freeH / 2;
        e.setPosition(x / freeW, y / freeH);
        nx.changed();
    }

    private void panel(float sw, float sh) {
        float w = 150, h = Math.min(sh - 20, 330), x = panelLeft ? 10 : sw - w - 10, y = (sh - h) / 2;
        c.shadow(x, y, w, h, 9, 0, 1.4f);
        c.round(x, y, w, h, 9, surf[0]);
        c.outline(x, y, w, h, 9, surf[4]);
        block(x, y, w, h);
        button(x + 8, y + 8, w - 40, t("Done"), true, done);
        button(x + w - 28, y + 8, 20, panelLeft ? "›" : "‹", false, () -> panelLeft = !panelLeft);
        clip(x, y + 32, w, h - 36);
        float cy = y + 34 - panelScroll, start = cy;
        c.text(t("Elements"), x + 10, cy, 8.5f, TEXT);
        cy += 14;
        for (HudElement e : hud.elements()) {
            if (e == selected) c.round(x + 6, cy - 1, w - 12, 17, 5, Canvas.alpha(accent, 0.18f));
            c.text(e.name, x + 12, cy + 4, 8, e == selected ? TEXT : MUTED);
            hit(x + 6, cy - 1, w - 40, 17, () -> { selected = e; });
            toggle("ed:" + e.id, x + w - 32, cy + 2, e.enabled, () -> { e.enabled = !e.enabled; selected = e; });
            cy += 19;
        }
        if (selected != null) {
            cy += 6;
            c.rect(x + 8, cy, w - 16, c.px, surf[4]);
            cy += 6;
            c.text(selected.name, x + 10, cy, 9, accent);
            cy += 14;
            for (Setting s : selected.settings) cy += settingRow("ed." + selected.id, s, x + 10, cy, w - 20) + 3;
            cy += settingRow("ed." + selected.id, selected.bind, x + 10, cy, w - 20) + 6;
            HudElement sel = selected;
            button(x + 10, cy, w - 20, t("Reset position"), false, () -> {
                HudElement d = (HudElement) new Modules().get(sel.id);
                sel.setPosition(d.fx, d.fy);
                sel.scale.reset();
                nx.changed();
            });
            cy += 24;
        }
        unclip();
        panelMax = Math.max(0, cy - start - (h - 40));
        panelScroll = Math.min(panelScroll, panelMax);
    }

    @Override public boolean keyDown(int key) {
        if (super.keyDown(key)) return true;
        if (selected == null) return false;
        float dx = key == Keys.LEFT ? -1 : key == Keys.RIGHT ? 1 : 0, dy = key == Keys.UP ? -1 : key == Keys.DOWN ? 1 : 0;
        if (dx == 0 && dy == 0) return false;
        float freeW = Math.max(1, screenW - selected.lastW), freeH = Math.max(1, screenH - selected.lastH);
        selected.setPosition(selected.fx + dx / freeW, selected.fy + dy / freeH);
        nx.changed();
        return true;
    }

    @Override protected void released() { nx.config.save(); }
}
