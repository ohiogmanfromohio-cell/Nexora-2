package dev.nexora.core.gui;

/** Drawing surface. Subclasses supply rectangles, text, clipping and skins; shapes are built here. */
public abstract class Canvas {
    /** Size of one physical pixel in the current units. */
    public float px = 1;

    public abstract void rect(float x, float y, float w, float h, int argb);
    public abstract void text(String s, float x, float y, float size, int argb);
    public abstract float textWidth(String s, float size);
    public abstract void pushClip(float x, float y, float w, float h);
    public abstract void popClip();
    /** Draws a player's face if known; returns false so the caller can draw a fallback. */
    public abstract boolean head(String name, float x, float y, float size);
    /** Front view of the local player's skin, 16 x 32 skin pixels at the given pixel size. */
    public abstract void skin(float x, float y, float pixel, boolean outerLayer);

    public static int alpha(int argb, float a) {
        int v = Math.round(((argb >>> 24) & 0xFF) * Math.max(0, Math.min(1, a)));
        return (v << 24) | (argb & 0xFFFFFF);
    }

    public static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int x = (a >>> shift) & 0xFF, y = (b >>> shift) & 0xFF;
            out |= Math.round(x + (y - x) * t) << shift;
        }
        return out;
    }

    public void gradient(float x, float y, float w, float h, int top, int bottom) {
        int steps = 24;
        for (int i = 0; i < steps; i++) rect(x, y + h * i / steps, w, h / steps, mix(top, bottom, (i + .5f) / steps));
    }

    /** Anti-aliased rounded rectangle: one fill for the body, scanlines only for the corners. */
    public void round(float x, float y, float w, float h, float r, int argb) {
        if ((argb >>> 24) == 0 || w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r < px) { rect(x, y, w, h, argb); return; }
        float step = Math.max(px, r / 10);
        int rows = Math.max(1, Math.round(r / step));
        step = r / rows;
        rect(x, y + r, w, h - 2 * r, argb);
        for (int i = 0; i < rows; i++) {
            float dy = r - (i + .5f) * step;
            float inset = r - (float) Math.sqrt(Math.max(0, r * r - dy * dy));
            for (int side = 0; side < 2; side++) {
                float yy = side == 0 ? y + i * step : y + h - (i + 1) * step;
                float whole = (float) Math.ceil(inset / px) * px;
                float cover = (whole - inset) / px;
                rect(x + whole, yy, w - 2 * whole, step, argb);
                if (cover > 0.05f) {
                    int edge = alpha(argb, cover);
                    rect(x + whole - px, yy, px, step, edge);
                    rect(x + w - whole, yy, px, step, edge);
                }
            }
        }
    }

    /** One-pixel rounded outline that does not overdraw the interior. */
    public void outline(float x, float y, float w, float h, float r, int argb) {
        r = Math.min(r, Math.min(w, h) / 2);
        float t = Math.max(px, 0.6f);
        rect(x + r, y, w - 2 * r, t, argb);
        rect(x + r, y + h - t, w - 2 * r, t, argb);
        rect(x, y + r, t, h - 2 * r, argb);
        rect(x + w - t, y + r, t, h - 2 * r, argb);
        int n = Math.max(2, Math.round(r * 1.4f / t));
        for (int i = 0; i < n; i++) {
            double a = (i + .5) / n * Math.PI / 2;
            float dx = (float) (Math.cos(a) * (r - t / 2)), dy = (float) (Math.sin(a) * (r - t / 2));
            rect(x + r - dx - t / 2, y + r - dy - t / 2, t, t, argb);
            rect(x + w - r + dx - t / 2, y + r - dy - t / 2, t, t, argb);
            rect(x + r - dx - t / 2, y + h - r + dy - t / 2, t, t, argb);
            rect(x + w - r + dx - t / 2, y + h - r + dy - t / 2, t, t, argb);
        }
    }

    public void shadow(float x, float y, float w, float h, float r, int rgb, float strength) {
        for (int i = 6; i >= 1; i--) {
            float g = i * 2f;
            round(x - g, y - g + 3, w + 2 * g, h + 2 * g, r + g, alpha(0xFF000000 | rgb, strength * (7 - i) / 60f));
        }
    }

    /** A tight, even glow around a panel. */
    public void halo(float x, float y, float w, float h, float r, int rgb, float strength) {
        for (int i = 4; i >= 1; i--) {
            float g = i * 1.4f;
            round(x - g, y - g, w + 2 * g, h + 2 * g, r + g, alpha(0xFF000000 | rgb, strength * (5 - i) / 48f));
        }
    }

    /**
     * A soft glow that hugs one rounded shape: many thin layers that fade smoothly outwards, each with the
     * shape's own corner radius grown by the same distance, so the light follows the outline.
     */
    public void bloom(float x, float y, float w, float h, float r, int rgb, float strength, float reach) {
        int layers = 9;
        for (int i = layers; i >= 1; i--) {
            float g = i * 1.25f * reach, fade = (layers - i + 1f) / layers;
            round(x - g, y - g, w + 2 * g, h + 2 * g, r + g, alpha(0xFF000000 | rgb, strength * fade * fade / 7f));
        }
    }

    /** Fills a polygon given as x,y pairs, with soft left and right edges. */
    public void polygon(float[] points, int argb) {
        int n = points.length / 2;
        float top = Float.MAX_VALUE, bottom = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            top = Math.min(top, points[i * 2 + 1]);
            bottom = Math.max(bottom, points[i * 2 + 1]);
        }
        float[] cross = new float[n];
        for (float y = (float) Math.floor(top / px) * px; y < bottom; y += px) {
            float mid = y + px / 2;
            int found = 0;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float x1 = points[i * 2], y1 = points[i * 2 + 1], x2 = points[j * 2], y2 = points[j * 2 + 1];
                if ((y1 <= mid) != (y2 <= mid)) cross[found++] = x1 + (x2 - x1) * (mid - y1) / (y2 - y1);
            }
            java.util.Arrays.sort(cross, 0, found);
            for (int i = 0; i + 1 < found; i += 2) {
                float from = (float) Math.ceil(cross[i] / px) * px, to = (float) Math.floor(cross[i + 1] / px) * px;
                if (to >= from) {
                    if (to > from) rect(from, y, to - from, px, argb);
                    rect(from - px, y, px, px, alpha(argb, (from - cross[i]) / px));
                    rect(to, y, px, px, alpha(argb, (cross[i + 1] - to) / px));
                }
            }
        }
    }

    public void line(float x1, float y1, float x2, float y2, float t, int argb) {
        if (Math.abs(y1 - y2) < .01f) { rect(Math.min(x1, x2) - t / 2, y1 - t / 2, Math.abs(x2 - x1) + t, t, argb); return; }
        if (Math.abs(x1 - x2) < .01f) { rect(x1 - t / 2, Math.min(y1, y2) - t / 2, t, Math.abs(y2 - y1) + t, argb); return; }
        float len = (float) Math.hypot(x2 - x1, y2 - y1);
        int n = Math.max(1, (int) Math.ceil(len / (t * .55f)));
        for (int i = 0; i <= n; i++) rect(x1 + (x2 - x1) * i / n - t / 2, y1 + (y2 - y1) * i / n - t / 2, t, t, argb);
    }

    public void textCentered(String s, float cx, float y, float size, int argb) {
        text(s, cx - textWidth(s, size) / 2, y, size, argb);
    }

    public String fit(String s, float size, float max) {
        if (textWidth(s, size) <= max) return s;
        while (s.length() > 1 && textWidth(s + "…", size) > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }
}
