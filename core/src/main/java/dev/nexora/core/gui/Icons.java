package dev.nexora.core.gui;

/** Small line icons. */
final class Icons {
    static void search(Canvas c, float x, float y, int color) {
        c.outline(x, y, 7, 7, 3.5f, color);
        c.line(x + 6, y + 6, x + 9, y + 9, 1, color);
    }
}
