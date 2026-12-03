package dev.nexora.core.media;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** A small square copy of an album cover, kept as plain pixels so both game versions can draw it. */
public final class Artwork {
    /** Largest side that is kept, and the largest file and picture that are opened at all. */
    public static final int SIZE = 96;
    public static final int MAX_BYTES = 2_000_000;
    private static final int MAX_SIDE = 4096;

    private final int[] pixels;
    private int cachedSide;
    private int[] cached;

    private Artwork(int[] pixels) { this.pixels = pixels; }

    /** Decodes a PNG or JPEG, cropped to a square. Returns null for anything unusable. */
    public static Artwork decode(byte[] file) {
        if (file == null || file.length == 0 || file.length > MAX_BYTES) return null;
        try {
            MemoryCacheImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(file));
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) return null;
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                // The size is checked before decoding, so a small file cannot demand a huge picture.
                if (reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE) return null;
                BufferedImage image = reader.read(0);
                int side = Math.min(image.getWidth(), image.getHeight());
                if (side < 1) return null;
                int left = (image.getWidth() - side) / 2, top = (image.getHeight() - side) / 2;
                int[] square = new int[side * side];
                image.getRGB(left, top, side, side, square, 0, side);
                return new Artwork(shrink(square, side, SIZE));
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }

    /** The cover as side x side ARGB pixels. The last size asked for is remembered. */
    public int[] pixels(int side) {
        side = Math.max(1, Math.min(SIZE, side));
        if (side != cachedSide) {
            cached = shrink(pixels, SIZE, side);
            cachedSide = side;
        }
        return cached;
    }

    /** Resizes by averaging every source pixel that falls in a cell, which avoids shimmer. */
    private static int[] shrink(int[] source, int from, int to) {
        int[] out = new int[to * to];
        for (int y = 0; y < to; y++) {
            int y0 = y * from / to, y1 = Math.max(y0 + 1, (y + 1) * from / to);
            for (int x = 0; x < to; x++) {
                int x0 = x * from / to, x1 = Math.max(x0 + 1, (x + 1) * from / to);
                int a = 0, r = 0, g = 0, b = 0, n = (y1 - y0) * (x1 - x0);
                for (int sy = y0; sy < y1; sy++) {
                    for (int sx = x0; sx < x1; sx++) {
                        int p = source[sy * from + sx];
                        a += p >>> 24; r += p >> 16 & 255; g += p >> 8 & 255; b += p & 255;
                    }
                }
                out[y * to + x] = a / n << 24 | r / n << 16 | g / n << 8 | b / n;
            }
        }
        return out;
    }
}
