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

    /** Smooth random values 0..1 that change gently across the plane. */
    static double noise(double x, double y) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        double fx = x - ix, fy = y - iy;
        double sx = fx * fx * (3 - 2 * fx), sy = fy * fy * (3 - 2 * fy);
        double top = lattice(ix, iy) + (lattice(ix + 1, iy) - lattice(ix, iy)) * sx;
        double bottom = lattice(ix, iy + 1) + (lattice(ix + 1, iy + 1) - lattice(ix, iy + 1)) * sx;
        return top + (bottom - top) * sy;
    }

    private static double lattice(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    /** A five-pointed star, as x,y pairs around its centre. */
    static final double[] STAR = star();
    static final double[] HEART = heart();

    private static double[] star() {
        double[] out = new double[20];
        for (int i = 0; i < 10; i++) {
            double a = Math.PI / 2 + i * Math.PI / 5, r = i % 2 == 0 ? 1 : 0.43;
            out[i * 2] = Math.cos(a) * r; out[i * 2 + 1] = Math.sin(a) * r;
        }
        return out;
    }

    private static double[] heart() {
        double[] out = new double[48];
        for (int i = 0; i < 24; i++) {
            double t = i * Math.PI * 2 / 24, s = Math.sin(t);
            out[i * 2] = s * s * s;
            out[i * 2 + 1] = (13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)) / 16 + 0.1;
        }
        return out;
    }

    /** A filled outline that faces the camera, such as a star or a heart, turned by spin. */
    void shape(double x, double y, double z, double[] outline, double size, double spin, int middle, int edge) {
        facing(x, y, z);
        int points = outline.length / 2;
        double cos = Math.cos(spin) * size, sin = Math.sin(spin) * size;
        for (int i = 0; i < points; i++) {
            int j = (i + 1) % points;
            corner(x, y, z, middle); corner(x, y, z, middle);
            on(x, y, z, outline[j * 2] * cos - outline[j * 2 + 1] * sin, outline[j * 2] * sin + outline[j * 2 + 1] * cos, edge);
            on(x, y, z, outline[i * 2] * cos - outline[i * 2 + 1] * sin, outline[i * 2] * sin + outline[i * 2 + 1] * cos, edge);
        }
    }

    private void on(double x, double y, double z, double across, double up, int color) {
        corner(x + axes[0] * across + axes[3] * up, y + axes[4] * up, z + axes[2] * across + axes[5] * up, color);
    }

    /** A soft glow with a filled shape on top. */
    void charm(double x, double y, double z, double[] outline, double size, double spin, int rgb, double alpha) {
        glow(x, y, z, size * 1.9, argb(rgb, alpha * 0.3));
        shape(x, y, z, outline, size, spin, argb(mix(rgb, 0xFFFFFF, 0.45), alpha), argb(rgb, alpha));
    }

    /** A jagged bolt of light between two points; a new seed gives it a new shape. */
    void bolt(double ax, double ay, double az, double bx, double by, double bz, int pieces, double jag, int seed,
              double half, int rgb, double alpha) {
        double px = ax, py = ay, pz = az;
        for (int i = 1; i <= pieces; i++) {
            double t = i / (double) pieces, wild = i == pieces ? 0 : jag;
            double cx = ax + (bx - ax) * t + (BodyEffects.hash(seed, i * 3) - 0.5) * wild;
            double cy = ay + (by - ay) * t + (BodyEffects.hash(seed, i * 3 + 1) - 0.5) * wild * 0.5;
            double cz = az + (bz - az) * t + (BodyEffects.hash(seed, i * 3 + 2) - 0.5) * wild;
            streak(px, py, pz, cx, cy, cz, half, rgb, alpha, alpha);
            px = cx; py = cy; pz = cz;
        }
    }

    private final double[][] flat = new double[4][3];
    private final int[] flatColor = new int[4];

    /**
     * A flat piece that can be seen from either side, such as a sheet of mist or a tumbling petal:
     * set its four corners with point(), then turnToViewer() sends them wound towards the camera.
     */
    void point(int i, double x, double y, double z, int color) {
        flat[i][0] = x; flat[i][1] = y; flat[i][2] = z; flatColor[i] = color;
    }

    void turnToViewer() {
        double[] a = flat[0], b = flat[1], c = flat[2], d = flat[3];
        double ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2], vx = d[0] - b[0], vy = d[1] - b[1], vz = d[2] - b[2];
        double towards = (uy * vz - uz * vy) * ((a[0] + c[0]) / 2 - camX) + (uz * vx - ux * vz) * ((a[1] + c[1]) / 2 - camY)
                + (ux * vy - uy * vx) * ((a[2] + c[2]) / 2 - camZ);
        for (int i = 0; i < 4; i++) {
            int k = towards > 0 ? (4 - i) % 4 : i;
            corner(flat[k][0], flat[k][1], flat[k][2], flatColor[k]);
        }
    }

    /** A tiny diamond facing the camera, far cheaper than a glow: one quad. */
    void sparkle(double x, double y, double z, double radius, int color) {
        facing(x, y, z);
        rim(x, y, z, 0, radius, color); rim(x, y, z, Math.PI / 2, radius, color);
        rim(x, y, z, Math.PI, radius, color); rim(x, y, z, Math.PI * 1.5, radius, color);
    }

    /** A filled circle facing the camera, moved across its own face by (dx, dy). */
    void disc(double x, double y, double z, double radius, int color, double dx, double dy) {
        double[] c = onFace(x, y, z, dx, dy);
        facing(x, y, z);
        for (int i = 0; i < 40; i++) {
            double a = i * Math.PI * 2 / 40, b = (i + 1) * Math.PI * 2 / 40;
            corner(c[0], c[1], c[2], color); corner(c[0], c[1], c[2], color);
            rim(c[0], c[1], c[2], b, radius, color); rim(c[0], c[1], c[2], a, radius, color);
        }
    }

    /** The point (across, up) on the plane facing the camera at the given centre. */
    double[] onFace(double x, double y, double z, double across, double up) {
        facing(x, y, z);
        // facing() points "right" the other way round for the viewer.
        return new double[]{x - axes[0] * across + axes[3] * up, y + axes[4] * up, z - axes[2] * across + axes[5] * up};
    }

    private static final int PUFF_CELLS = 5;
    private final double[] cloudAlpha = new double[(PUFF_CELLS + 1) * (PUFF_CELLS + 1)];

    /** A soft puff with a ragged outline: a small grid whose opacity follows noise and fades to the rim. */
    void cloud(double x, double y, double z, double halfWide, double halfTall, int rgb, double alpha, double u, double v) {
        facing(x, y, z);
        for (int i = 0; i <= PUFF_CELLS; i++) {
            for (int j = 0; j <= PUFF_CELLS; j++) {
                double a = i * 2.0 / PUFF_CELLS - 1, b = j * 2.0 / PUFF_CELLS - 1;
                double round = clamp(1 - (a * a + b * b));
                cloudAlpha[i * (PUFF_CELLS + 1) + j] = alpha * round * (0.2 + 1.3 * noise(u + a * 1.7, v + b * 1.7));
            }
        }
        for (int i = 0; i < PUFF_CELLS; i++) {
            for (int j = 0; j < PUFF_CELLS; j++) {
                int k = i * (PUFF_CELLS + 1) + j, m = k + PUFF_CELLS + 1;
                if (cloudAlpha[k] + cloudAlpha[k + 1] + cloudAlpha[m] + cloudAlpha[m + 1] < 0.012) continue;
                cloudPoint(x, y, z, i, j, halfWide, halfTall, rgb, cloudAlpha[k]);
                cloudPoint(x, y, z, i + 1, j, halfWide, halfTall, rgb, cloudAlpha[m]);
                cloudPoint(x, y, z, i + 1, j + 1, halfWide, halfTall, rgb, cloudAlpha[m + 1]);
                cloudPoint(x, y, z, i, j + 1, halfWide, halfTall, rgb, cloudAlpha[k + 1]);
            }
        }
    }

    private void cloudPoint(double x, double y, double z, int i, int j, double halfWide, double halfTall, int rgb, double alpha) {
        double a = (i * 2.0 / PUFF_CELLS - 1) * halfWide, b = (j * 2.0 / PUFF_CELLS - 1) * halfTall;
        corner(x + axes[0] * a + axes[3] * b, y + axes[1] * a + axes[4] * b, z + axes[2] * a + axes[5] * b, argb(rgb, alpha));
    }

    private final double[] axes = new double[6];

    /** Two unit vectors spanning the plane that faces the camera from the given point. */
    private void facing(double x, double y, double z) {
        double dx = x - camX, dy = y - camY, dz = z - camZ;
        double flat = Math.sqrt(dx * dx + dz * dz);
        double rx = flat < 1e-6 ? 1 : -dz / flat, rz = flat < 1e-6 ? 0 : dx / flat;
        double ux = dy * rz, uy = dz * rx - dx * rz, uz = -dy * rx;
        double len = Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (len < 1e-6) { ux = 0; uy = 0; uz = -1; len = 1; }
        axes[0] = rx; axes[1] = 0; axes[2] = rz; axes[3] = -ux / len; axes[4] = -uy / len; axes[5] = -uz / len;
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
