package dev.nexora.forge;

import dev.nexora.core.VideoOptions;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;

/** The ordinary video settings, as changed from Minecraft's own options menu. */
final class McVideo implements VideoOptions {
    private final Minecraft mc = Minecraft.getMinecraft();

    @Override public boolean supports(Option option) { return option != Option.ENTITY_SHADOWS; }

    @Override public int read(Option option) {
        GameSettings o = mc.gameSettings;
        switch (option) {
            case RENDER_DISTANCE: return o.renderDistanceChunks;
            case PARTICLES: return o.particleSetting;
            case GRAPHICS: return o.fancyGraphics ? 1 : 0;
            case SMOOTH_LIGHTING: return o.ambientOcclusion;
            case CLOUDS: return o.clouds;
            default: return 0;
        }
    }

    @Override public void write(Option option, int value) {
        GameSettings o = mc.gameSettings;
        switch (option) {
            case RENDER_DISTANCE: o.renderDistanceChunks = value; break;
            case PARTICLES: o.particleSetting = value; break;
            case GRAPHICS: o.fancyGraphics = value != 0; break;
            case SMOOTH_LIGHTING: o.ambientOcclusion = value; break;
            case CLOUDS: o.clouds = value; break;
            default: break;
        }
    }

    /** In 1.8.9, particle setting 2 means "minimal"; every other setting is off or lowest at 0. */
    @Override public int lowest(Option option) { return option == Option.PARTICLES ? 2 : 0; }

    @Override public void applied(Set<Option> changed) {
        if (mc.theWorld != null && (changed.contains(Option.GRAPHICS) || changed.contains(Option.SMOOTH_LIGHTING)))
            mc.renderGlobal.loadRenderers();
    }
}
