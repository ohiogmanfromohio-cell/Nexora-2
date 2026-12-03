package dev.nexora.core.gui;

import java.util.Arrays;

/**
 * Collects flat rectangles so a platform can hand them to the game together. The menus are built
 * from thousands of small rectangles; submitting each one separately is far too slow. Not
 * thread safe. Coordinates are whole pixels and drawing order is kept.
 */
public final class QuadBatch {
    /** Numbers per rectangle: left, top, right, bottom, top colour, bottom colour. */
    public static final int STRIDE = 6;

    private int[] data = new int[STRIDE * 256];
    private int size, left, top, right, bottom;

    public void add(int x1, int y1, int x2, int y2, int topArgb, int bottomArgb) {
        if (x2 <= x1 || y2 <= y1 || (topArgb >>> 24 | bottomArgb >>> 24) == 0) return;
        if (size + STRIDE > data.length) data = Arrays.copyOf(data, data.length * 2);
        if (size == 0) {
            left = x1; top = y1; right = x2; bottom = y2;
        } else {
            left = Math.min(left, x1); top = Math.min(top, y1);
            right = Math.max(right, x2); bottom = Math.max(bottom, y2);
        }
        data[size++] = x1; data[size++] = y1; data[size++] = x2; data[size++] = y2;
        data[size++] = topArgb; data[size++] = bottomArgb;
    }

    public boolean isEmpty() { return size == 0; }
    public int count() { return size / STRIDE; }
    public int left() { return left; }
    public int top() { return top; }
    public int right() { return right; }
    public int bottom() { return bottom; }

    /** A copy of the collected rectangles; the batch is then empty and can be reused. */
    public int[] take() {
        int[] taken = Arrays.copyOf(data, size);
        size = 0;
        return taken;
    }

    public void clear() { size = 0; }
}
