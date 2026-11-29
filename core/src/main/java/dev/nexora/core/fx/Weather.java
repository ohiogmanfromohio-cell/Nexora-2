package dev.nexora.core.fx;

import dev.nexora.core.Module;
import dev.nexora.core.Nexora;

/**
 * Client-only rain or snow using the game's own textures, laid out the way vanilla draws weather:
 * one upright sheet per block column, never below the highest block, so it stays out of buildings.
 */
final class Weather {
    private final Nexora nx;
    private final Quads q;
    private final Module module;

    Weather(Nexora nx, Quads q) { this.nx = nx; this.q = q; module = nx.modules.get("weather"); }

    void render(WorldView view, WorldSink out) {
        if (!module.enabled || nx.effectsPaused()) return;
        boolean snow = module.pick("type").equals("Snow");
        int radius = (int) module.num("radius");
        float strength = (float) module.num("intensity");
        int bx = (int) Math.floor(view.x), by = (int) Math.floor(view.y), bz = (int) Math.floor(view.z);
        int light = (int) ((0.3f + 0.7f * view.ambient) * 255);
        int rgb = light << 16 | light << 8 | light;
        out.begin(snow ? WorldSink.SNOW : WorldSink.RAIN);
        for (int z = bz - radius; z <= bz + radius; z++) for (int x = bx - radius; x <= bx + radius; x++) {
            int dx = x - bx, dz = z - bz;
            if (dx * dx + dz * dz > radius * radius) continue;
            int top = view.rainHeight(x, z);
            int low = Math.max(top, by - radius), high = Math.max(top, by + radius);
            if (low == high) continue;
            double ox = x + 0.5 - view.x, oz = z + 0.5 - view.z;
            float far = (float) Math.min(1, Math.sqrt(ox * ox + oz * oz) / radius);
            float alpha = ((1 - far * far) * (snow ? 0.4f : 0.5f) + (snow ? 0.5f : 0.45f)) * strength;
            int argb = (int) (SkyMath.clamp(alpha) * 255) << 24 | rgb;
            // Each column gets its own fixed phase so the sheets never move in step.
            int seed = x * x * 3121 + x * 45238971 + z * z * 418711 + z * 13761;
            double phase = ((seed >>> 8) & 1023) / 1024.0;
            double scroll;
            if (snow) scroll = ((view.ticks & 511) + view.partial) / 512.0 + phase;
            else scroll = (((view.ticks + seed) & 31) + view.partial) / 32.0 * (3 + phase);
            double sway = snow ? Math.sin((view.ticks + view.partial) * 0.04 + phase * 6.283) * 0.12 : 0;
            // The sheet is turned to face the viewer.
            double len = Math.sqrt(dx * dx + dz * dz);
            double hx = len < 0.5 ? 0.5 : -dz / len * 0.5, hz = len < 0.5 ? 0 : dx / len * 0.5;
            column(ox + sway, oz, hx, hz, low, high, view.y, scroll, snow ? phase : 0, argb);
        }
        out.end();
    }

    /** Splits the sheet wherever the texture repeats, so no texture wrapping is required. */
    private void column(double x, double z, double hx, double hz, double low, double high, double eyeY,
                        double scroll, double uShift, int argb) {
        double v = low * 0.25 + scroll, end = high * 0.25 + scroll;
        while (v < end - 1e-6) {
            double tile = Math.floor(v + 1e-6), next = Math.min(end, tile + 1);
            double y0 = (v - scroll) * 4 - eyeY, y1 = (next - scroll) * 4 - eyeY;
            double v0 = Math.max(0, v - tile), v1 = next - tile;
            q.corner(x - hx, y0, z - hz, 0, v0, argb);
            q.corner(x + hx, y0, z + hz, 1, v0, argb);
            q.corner(x + hx, y1, z + hz, 1, v1, argb);
            q.corner(x - hx, y1, z - hz, 0, v1, argb);
            v = next;
        }
    }
}
