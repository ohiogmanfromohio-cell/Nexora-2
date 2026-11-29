package dev.nexora.core.gui;

/** Original line icons on a 12x12 grid. Each array is a polyline of x,y pairs. */
final class Icons {
    private static final int[][][] DATA = {
        {{1,6, 6,1, 11,6}, {3,5, 3,11, 9,11, 9,5}},                                   // Home
        {{2,10, 10,2}, {10,2, 10,5}, {10,2, 7,2}, {2,7, 5,10}},                        // Combat
        {{2,2, 6,6, 2,10}, {6,2, 10,6, 6,10}},                                         // Movement
        {{6,1, 7,5, 11,6, 7,7, 6,11, 5,7, 1,6, 5,5, 6,1}},                             // Visuals
        {{4,2, 8,2, 8,6, 4,6, 4,2}, {2,11, 2,9, 4,8, 8,8, 10,9, 10,11}},               // Player
        {{4,1, 8,1, 11,4, 11,8, 8,11, 4,11, 1,8, 1,4, 4,1}, {1,6, 11,6}, {6,1, 6,11}}, // World
        {{1,2, 11,2, 11,10, 1,10, 1,2}, {3,4, 6,4}, {7,8, 9,8}},                       // HUD
        {{4,1, 1,3, 2,6, 3,5, 3,11, 9,11, 9,5, 10,6, 11,3, 8,1, 6,3, 4,1}},            // Skin
        {{2,3, 5,3, 5,6, 2,6, 2,3}, {1,11, 1,8, 6,8, 6,11}, {8,2, 10,2, 10,5, 8,5}, {8,7, 11,7, 11,10}}, // Friends
        {{1,3, 11,3}, {1,9, 11,9}, {4,1, 4,5}, {8,7, 8,11}},                           // Settings
        {{6,1, 6,4}, {6,8, 6,11}, {1,6, 4,6}, {8,6, 11,6}},                           // Crosshair
    };

    static void draw(Canvas c, int index, float x, float y, float size, int color) {
        float u = size / 12f;
        for (int[] p : DATA[index])
            for (int i = 0; i + 3 < p.length; i += 2)
                c.line(x + p[i] * u, y + p[i + 1] * u, x + p[i + 2] * u, y + p[i + 3] * u, Math.max(c.px, u), color);
    }

    static void search(Canvas c, float x, float y, int color) {
        c.outline(x, y, 7, 7, 3.5f, color);
        c.line(x + 6, y + 6, x + 9, y + 9, 1, color);
    }

    static void chevron(Canvas c, float cx, float cy, float open, int color) {
        float d = 2.2f * (1 - 2 * open);
        c.line(cx - 3.5f, cy - d / 1.4f, cx, cy + d / 1.4f, 1, color);
        c.line(cx, cy + d / 1.4f, cx + 3.5f, cy - d / 1.4f, 1, color);
    }
}
