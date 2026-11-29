package dev.nexora.core.fx;

/** Collects four corners and emits them wound so the front faces the camera. Also holds the shared shapes. */
final class Quads {
    private final float[] p = new float[20];
    private final int[] color = new int[4];
    private int n;
    WorldSink out;
    /** Camera position relative to the eyes; zero in first person. */
    double camX, camY, camZ;
    /** Quads emitted since the last reset. */
    int count;

    void corner(double x, double y, double z, double u, double v, int argb) {
        int o = n * 5;
        p[o] = (float) x; p[o + 1] = (float) y; p[o + 2] = (float) z; p[o + 3] = (float) u; p[o + 4] = (float) v;
        color[n] = argb;
        if (++n == 4) flush();
    }

    void corner(double x, double y, double z, int argb) { corner(x, y, z, 0, 0, argb); }

    private void flush() {
        n = 0;
        if (((color[0] | color[1] | color[2] | color[3]) >>> 24) == 0) return;
        // Cross product of the diagonals; works for triangles written as quads too.
        float ax = p[10] - p[0], ay = p[11] - p[1], az = p[12] - p[2];
        float bx = p[15] - p[5], by = p[16] - p[6], bz = p[17] - p[7];
        double dot = (ay * bz - az * by) * ((p[0] + p[10]) / 2 - camX) + (az * bx - ax * bz) * ((p[1] + p[11]) / 2 - camY)
                + (ax * by - ay * bx) * ((p[2] + p[12]) / 2 - camZ);
        count++;
        if (dot > 0) for (int i = 3; i >= 0; i--) emit(i);
        else for (int i = 0; i < 4; i++) emit(i);
    }

    private void emit(int i) {
        int o = i * 5;
        out.vertex(p[o], p[o + 1], p[o + 2], p[o + 3], p[o + 4], color[i]);
    }

    // ---------------------------------------------------------------- shapes

    static int argb(int rgb, double alpha) {
        int a = (int) (Math.max(0, Math.min(1, alpha)) * 255);
        return a << 24 | (rgb & 0xFFFFFF);
    }

    static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }

    static double clamp(double v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    /** Fades anything about to hit the camera, so effects never fill the screen. */
    double near(double x, double y, double z) {
        double dx = x - camX, dy = y - camY, dz = z - camZ;
        return clamp((Math.sqrt(dx * dx + dy * dy + dz * dz) - 0.45) / 0.8);
    }

    /** A tapered line segment drawn as a thin quad turned towards the camera. */
    void beam(double ax, double ay, double az, double bx, double by, double bz,
              double halfA, double halfB, int colorA, int colorB) {
        double ex = bx - ax, ey = by - ay, ez = bz - az;
        double mx = (ax + bx) / 2 - camX, my = (ay + by) / 2 - camY, mz = (az + bz) / 2 - camZ;
        double sx = ey * mz - ez * my, sy = ez * mx - ex * mz, sz = ex * my - ey * mx;
        double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1e-7) return;
        sx /= len; sy /= len; sz /= len;
        corner(ax + sx * halfA, ay + sy * halfA, az + sz * halfA, colorA);
        corner(bx + sx * halfB, by + sy * halfB, bz + sz * halfB, colorB);
        corner(bx - sx * halfB, by - sy * halfB, bz - sz * halfB, colorB);
        corner(ax - sx * halfA, ay - sy * halfA, az - sz * halfA, colorA);
    }

    /** A line with a soft glow around a bright core. */
    void streak(double ax, double ay, double az, double bx, double by, double bz, double half, int rgb, double alphaA, double alphaB) {
        beam(ax, ay, az, bx, by, bz, half * 3, half * 3, argb(rgb, alphaA * 0.18), argb(rgb, alphaB * 0.18));
        beam(ax, ay, az, bx, by, bz, half, half, argb(mix(rgb, 0xFFFFFF, 0.25), alphaA), argb(mix(rgb, 0xFFFFFF, 0.25), alphaB));
    }

    private final double[] axes = new double[6];

    /** Two unit vectors spanning the plane that faces the camera from the given point. */
    private void facing(double x, double y, double z) {
        double dx = x - camX, dy = y - camY, dz = z - camZ;
        double flat = Math.sqrt(dx * dx + dz * dz);
        double rx = flat < 1e-6 ? 1 : -dz / flat, rz = flat < 1e-6 ? 0 : dx / flat;
        double ux = dy * rz, uy = dz * rx - dx * rz, uz = -dy * rx;
        double len = Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (len < 1e-6) { ux = 0; uy = 0; uz = 1; len = 1; }
        axes[0] = rx; axes[1] = 0; axes[2] = rz; axes[3] = ux / len; axes[4] = uy / len; axes[5] = uz / len;
    }

    /** A round soft light: solid colour in the middle, fading to nothing at the rim. */
    void glow(double x, double y, double z, double radius, int center) {
        facing(x, y, z);
        int edge = center & 0xFFFFFF, sides = 12;
        for (int i = 0; i < sides; i++) {
            double a = i * Math.PI * 2 / sides, b = (i + 1) * Math.PI * 2 / sides;
            corner(x, y, z, center); corner(x, y, z, center);
            rim(x, y, z, b, radius, edge); rim(x, y, z, a, radius, edge);
        }
    }

    /** A soft-edged ring that always faces the camera. */
    void halo(double x, double y, double z, double radius, double width, int color) {
        facing(x, y, z);
        int clear = color & 0xFFFFFF, sides = 40;
        for (int i = 0; i < sides; i++) {
            double a = i * Math.PI * 2 / sides, b = (i + 1) * Math.PI * 2 / sides;
            double inner = Math.max(0, radius - width);
            rim(x, y, z, a, inner, clear); rim(x, y, z, b, inner, clear);
            rim(x, y, z, b, radius, color); rim(x, y, z, a, radius, color);
            rim(x, y, z, a, radius, color); rim(x, y, z, b, radius, color);
            rim(x, y, z, b, radius + width * 0.4, clear); rim(x, y, z, a, radius + width * 0.4, clear);
        }
    }

    private void rim(double x, double y, double z, double angle, double radius, int color) {
        double c = Math.cos(angle) * radius, s = Math.sin(angle) * radius;
        corner(x + axes[0] * c + axes[3] * s, y + axes[1] * c + axes[4] * s, z + axes[2] * c + axes[5] * s, color);
    }

    /** A flat horizontal ring that glows inward and has a crisp-soft outer edge. */
    void ring(double x, double y, double z, double r, double width, double from, double sweep, int rgb, double alpha) {
        int segments = Math.max(8, (int) (64 * sweep / (Math.PI * 2)));
        double inner = Math.max(0, r - width * 2.2);
        for (int i = 0; i < segments; i++) {
            double a = from + sweep * i / segments, b = from + sweep * (i + 1) / segments;
            band(x, y, z, a, b, inner, r, argb(rgb, 0), argb(rgb, alpha));
            band(x, y, z, a, b, r, r + width * 0.35, argb(rgb, alpha), argb(rgb, 0));
        }
    }

    private void band(double x, double y, double z, double a, double b, double r0, double r1, int c0, int c1) {
        corner(x + Math.cos(a) * r0, y, z + Math.sin(a) * r0, c0);
        corner(x + Math.cos(b) * r0, y, z + Math.sin(b) * r0, c0);
        corner(x + Math.cos(b) * r1, y, z + Math.sin(b) * r1, c1);
        corner(x + Math.cos(a) * r1, y, z + Math.sin(a) * r1, c1);
    }
}
