package dev.nexora.core.gui;

/** The NEXORA mark: a lightning bolt on an accent-coloured tile. */
public final class Logo {
    private Logo() { }

    /** The bolt's corners in a 1 x 1 box. */
    private static final float[] BOLT = {0.60f, 0.00f, 0.16f, 0.57f, 0.45f, 0.57f, 0.34f, 1.00f, 0.86f, 0.38f,
            0.56f, 0.38f, 0.72f, 0.00f};

    public static void bolt(Canvas c, float x, float y, float width, float height, int argb) {
        float[] p = new float[BOLT.length];
        for (int i = 0; i < p.length; i += 2) {
            p[i] = x + BOLT[i] * width;
            p[i + 1] = y + BOLT[i + 1] * height;
        }
        c.polygon(p, argb);
    }

    public static void tile(Canvas c, float x, float y, float size, int accent) {
        int solid = accent | 0xFF000000;
        c.halo(x, y, size, size, size * 0.3f, solid & 0xFFFFFF, 1.5f);
        c.round(x, y, size, size, size * 0.3f, Canvas.mix(solid, 0xFF0B0C14, 0.25f));
        // A lighter upper half gives the tile some depth.
        c.round(x + 1, y + 1, size - 2, size * 0.5f, size * 0.26f, 0x26FFFFFF);
        bolt(c, x + size * 0.21f + 0.6f, y + size * 0.15f + 0.8f, size * 0.58f, size * 0.72f, 0x55000000);
        bolt(c, x + size * 0.21f, y + size * 0.14f, size * 0.58f, size * 0.72f, 0xFFFFFFFF);
    }
}
