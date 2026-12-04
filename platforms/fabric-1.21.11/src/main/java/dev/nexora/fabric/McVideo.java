package dev.nexora.fabric;

import dev.nexora.core.VideoOptions;
import java.util.Set;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.option.GameOptions;
import net.minecraft.particle.ParticlesMode;

/** The ordinary video settings, as changed from Minecraft's own options menu. */
final class McVideo implements VideoOptions {
    private final MinecraftClient mc = MinecraftClient.getInstance();

    @Override public boolean supports(Option option) { return true; }

    @Override public int read(Option option) {
        GameOptions o = mc.options;
        return switch (option) {
            case RENDER_DISTANCE -> o.getViewDistance().getValue();
            case PARTICLES -> o.getParticles().getValue().ordinal();
            case GRAPHICS -> o.getCutoutLeaves().getValue() ? 1 : 0;
            case SMOOTH_LIGHTING -> o.getAo().getValue() ? 1 : 0;
            case ENTITY_SHADOWS -> o.getEntityShadows().getValue() ? 1 : 0;
            case CLOUDS -> o.getCloudRenderMode().getValue().ordinal();
            case VSYNC -> o.getEnableVsync().getValue() ? 1 : 0;
            case FRAME_LIMIT -> o.getMaxFps().getValue();
            case ENTITY_DISTANCE -> (int) Math.round(o.getEntityDistanceScaling().getValue() * 100);
            case BIOME_BLEND -> o.getBiomeBlendRadius().getValue();
            case TRANSPARENCY -> o.getImprovedTransparency().getValue() ? 1 : 0;
            case SIMULATION_DISTANCE -> o.getSimulationDistance().getValue();
            case WEATHER_RADIUS -> o.getWeatherRadius().getValue();
        };
    }

    @Override public void write(Option option, int value) {
        GameOptions o = mc.options;
        switch (option) {
            case RENDER_DISTANCE -> o.getViewDistance().setValue(value);
            case PARTICLES -> o.getParticles().setValue(ParticlesMode.values()[value]);
            case GRAPHICS -> o.getCutoutLeaves().setValue(value != 0);
            case SMOOTH_LIGHTING -> o.getAo().setValue(value != 0);
            case ENTITY_SHADOWS -> o.getEntityShadows().setValue(value != 0);
            case CLOUDS -> o.getCloudRenderMode().setValue(CloudRenderMode.values()[value]);
            case VSYNC -> o.getEnableVsync().setValue(value != 0);
            case FRAME_LIMIT -> o.getMaxFps().setValue(value);
            case ENTITY_DISTANCE -> o.getEntityDistanceScaling().setValue(value / 100.0);
            case BIOME_BLEND -> o.getBiomeBlendRadius().setValue(value);
            case TRANSPARENCY -> o.getImprovedTransparency().setValue(value != 0);
            case SIMULATION_DISTANCE -> o.getSimulationDistance().setValue(value);
            case WEATHER_RADIUS -> o.getWeatherRadius().setValue(value);
        }
    }

    @Override public int lowest(Option option) {
        return switch (option) {
            case PARTICLES -> ParticlesMode.MINIMAL.ordinal();
            case CLOUDS -> CloudRenderMode.OFF.ordinal();
            case FRAME_LIMIT -> 260; // the slider's "Unlimited"
            case ENTITY_DISTANCE -> 50;
            default -> 0;
        };
    }

    @Override public void applied(Set<Option> changed) {
        if (mc.world != null && (changed.contains(Option.GRAPHICS) || changed.contains(Option.SMOOTH_LIGHTING)
                || changed.contains(Option.BIOME_BLEND) || changed.contains(Option.TRANSPARENCY)))
            mc.worldRenderer.reload();
    }
}
