package dev.nexora.fabric;

import dev.nexora.core.fx.WorldScene;
import dev.nexora.core.fx.WorldSink;
import dev.nexora.core.fx.WorldView;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

/** Draws the core's world cosmetics with the game's own depth-tested render layers. */
final class McWorld extends WorldView implements WorldSink {
    /** A single white pixel, so flat colours can use a layer that writes depth. */
    private static final Identifier WHITE_TEXTURE = Identifier.of("nexora", "textures/white.png");
    private static final Identifier RAIN_TEXTURE = Identifier.ofVanilla("textures/environment/rain.png");
    private static final Identifier SNOW_TEXTURE = Identifier.ofVanilla("textures/environment/snow.png");

    private final MinecraftClient mc = MinecraftClient.getInstance();
    private VertexConsumerProvider consumers;
    private VertexConsumer buffer;
    private MatrixStack.Entry entry;
    private boolean textured;

    void render(WorldScene scene, WorldRenderContext context, long tickCount) {
        if (mc.player == null || mc.world == null || !scene.active()) return;
        partial = mc.getRenderTickCounter().getTickProgress(false);
        Vec3d eye = mc.player.getCameraPosVec(partial);
        x = eye.x; y = eye.y; z = eye.z;
        feetY = mc.player.getLerpedPos(partial).y;
        onGround = mc.player.isOnGround();
        timeOfDay = mc.world.getTimeOfDay();
        ticks = tickCount;
        renderChunks = mc.options.getViewDistance().getValue();
        ambient = McPlatform.ambientAtPlayer();
        consumers = context.consumers();
        if (consumers == null) return;

        yaw = mc.player.getYaw();
        pitch = mc.player.getPitch();
        bodyYaw = mc.player.lastBodyYaw + (mc.player.bodyYaw - mc.player.lastBodyYaw) * partial;
        bodyVisible = !mc.player.isSpectator() && !mc.player.isInvisible();
        // Core coordinates are relative to the eyes; the renderer's origin is the camera.
        Vec3d camera = context.worldState().cameraRenderState.pos;
        cameraX = camera.x - eye.x; cameraY = camera.y - eye.y; cameraZ = camera.z - eye.z;
        MatrixStack matrices = context.matrices();
        matrices.push();
        matrices.translate(eye.x - camera.x, eye.y - camera.y, eye.z - camera.z);
        entry = matrices.peek();
        try {
            scene.render(this, this);
        } finally {
            matrices.pop();
            buffer = null;
        }
    }

    @Override public int rainHeight(int blockX, int blockZ) {
        return mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, blockX, blockZ);
    }

    @Override public void begin(int layer) {
        textured = layer != COLOR;
        RenderLayer type;
        if (layer == COLOR) type = RenderLayers.debugQuads();
        else if (layer == SOLID) type = RenderLayers.entityCutoutNoCull(WHITE_TEXTURE);
        else type = RenderLayers.entityTranslucent(layer == SNOW ? SNOW_TEXTURE : RAIN_TEXTURE);
        buffer = consumers.getBuffer(type);
    }

    @Override public void vertex(float vx, float vy, float vz, float u, float v, int argb) {
        VertexConsumer vertex = buffer.vertex(entry, vx, vy, vz).color(argb);
        if (textured) vertex.texture(u, v).overlay(OverlayTexture.DEFAULT_UV)
                .light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(entry, 0, 1, 0);
    }

    @Override public void end() { }
}
