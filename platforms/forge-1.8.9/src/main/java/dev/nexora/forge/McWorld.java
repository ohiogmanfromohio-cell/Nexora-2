package dev.nexora.forge;

import dev.nexora.core.fx.WorldScene;
import dev.nexora.core.fx.WorldSink;
import dev.nexora.core.fx.WorldView;
import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import dev.nexora.core.fx.WorldView.Target;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.IProjectile;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFireball;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** Draws the core's world cosmetics after the 1.8.9 world, with the depth test on. */
final class McWorld extends WorldView implements WorldSink {
    private static final ResourceLocation RAIN_TEXTURE = new ResourceLocation("textures/environment/rain.png");
    private static final ResourceLocation SNOW_TEXTURE = new ResourceLocation("textures/environment/snow.png");

    private final Minecraft mc = Minecraft.getMinecraft();
    private final FloatBuffer view = BufferUtils.createFloatBuffer(16);
    private double offsetX, offsetY, offsetZ;
    private boolean textured;

    void render(WorldScene scene, float partialTicks, long tickCount) {
        EntityPlayerSP p = mc.thePlayer;
        Entity camera = mc.getRenderViewEntity();
        if (p == null || camera == null || mc.theWorld == null || !scene.active()) return;
        partial = partialTicks;
        x = lerp(p.lastTickPosX, p.posX, partialTicks);
        feetY = lerp(p.lastTickPosY, p.posY, partialTicks);
        y = feetY + p.getEyeHeight();
        z = lerp(p.lastTickPosZ, p.posZ, partialTicks);
        // At this point the 1.8.9 renderer's origin is the view entity's feet.
        offsetX = x - lerp(camera.lastTickPosX, camera.posX, partialTicks);
        offsetY = y - lerp(camera.lastTickPosY, camera.posY, partialTicks);
        offsetZ = z - lerp(camera.lastTickPosZ, camera.posZ, partialTicks);
        onGround = p.onGround;
        yaw = p.prevRotationYaw + (p.rotationYaw - p.prevRotationYaw) * partialTicks;
        pitch = p.prevRotationPitch + (p.rotationPitch - p.prevRotationPitch) * partialTicks;
        bodyYaw = p.prevRenderYawOffset + (p.renderYawOffset - p.prevRenderYawOffset) * partialTicks;
        bodyVisible = !p.isSpectator() && !p.isInvisible();
        collect(p, scene.hitboxRange(), partialTicks);
        outline(scene.replacesBlockOutline());
        locateCamera();
        timeOfDay = mc.theWorld.getWorldTime();
        ticks = tickCount;
        renderChunks = mc.gameSettings.renderDistanceChunks;
        ambient = lightAtEyes();

        boolean fog = GL11.glIsEnabled(GL11.GL_FOG);
        mc.entityRenderer.disableLightmap();
        GlStateManager.pushMatrix();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.disableAlpha();
        GlStateManager.disableCull();
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        GlStateManager.color(1f, 1f, 1f, 1f);
        try {
            scene.render(this, this);
        } finally {
            GlStateManager.shadeModel(GL11.GL_FLAT);
            GlStateManager.depthMask(true);
            if (fog) GlStateManager.enableFog();
            GlStateManager.enableCull();
            GlStateManager.enableAlpha();
            GlStateManager.disableBlend();
            GlStateManager.enableTexture2D();
            GlStateManager.color(1f, 1f, 1f, 1f);
            GlStateManager.popMatrix();
        }
    }

    /** The block you are looking at, so Block Outline can draw it. */
    private void outline(boolean wanted) {
        blockBoxes.clear();
        net.minecraft.util.MovingObjectPosition hit = mc.objectMouseOver;
        if (!wanted || hit == null || hit.typeOfHit != net.minecraft.util.MovingObjectPosition.MovingObjectType.BLOCK) return;
        net.minecraft.block.Block block = mc.theWorld.getBlockState(hit.getBlockPos()).getBlock();
        net.minecraft.util.AxisAlignedBB box = block.getSelectedBoundingBox(mc.theWorld, hit.getBlockPos());
        if (box != null) blockBoxes.add(new double[]{box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ});
    }

    /** Hands the core the true box of every nearby entity you could see. */
    private void collect(EntityPlayerSP self, double range, float partialTicks) {
        targets.clear();
        hitboxesAllowed = !self.hasReducedDebug();
        if (range <= 0 || !hitboxesAllowed) return;
        double limit = range * range;
        for (Object o : mc.theWorld.loadedEntityList) {
            Entity e = (Entity) o;
            if (e.isInvisible() || e.isDead) continue;
            double ex = lerp(e.lastTickPosX, e.posX, partialTicks), ey = lerp(e.lastTickPosY, e.posY, partialTicks),
                    ez = lerp(e.lastTickPosZ, e.posZ, partialTicks);
            double dx = ex - x, dy = ey - y, dz = ez - z;
            if (dx * dx + dy * dy + dz * dz > limit) continue;
            int kind = e instanceof EntityPlayer ? Target.PLAYER
                    : e instanceof IMob ? Target.HOSTILE
                    : e instanceof EntityItem ? Target.ITEM
                    : e instanceof IProjectile || e instanceof EntityFireball ? Target.PROJECTILE
                    : e instanceof EntityLivingBase ? Target.PASSIVE : Target.OTHER;
            double half = e.width / 2.0;
            Target t = target(kind, e == self, false, ex - half, ey, ez - half, ex + half, ey + e.height, ez + half);
            if (e instanceof EntityLivingBase) {
                t.eye = e.getEyeHeight();
                net.minecraft.util.Vec3 look = e.getLook(partialTicks);
                t.lookX = look.xCoord; t.lookY = look.yCoord; t.lookZ = look.zCoord;
            }
        }
    }

    /**
     * Reads the camera position back from the view matrix, which includes the third person pull-back.
     * For a rotation R and translation t the camera sits at -transpose(R) * t.
     */
    private void locateCamera() {
        view.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, view);
        float tx = view.get(12), ty = view.get(13), tz = view.get(14);
        cameraX = -(view.get(0) * tx + view.get(1) * ty + view.get(2) * tz) - offsetX;
        cameraY = -(view.get(4) * tx + view.get(5) * ty + view.get(6) * tz) - offsetY;
        cameraZ = -(view.get(8) * tx + view.get(9) * ty + view.get(10) * tz) - offsetZ;
    }

    private float lightAtEyes() {
        BlockPos pos = new BlockPos(x, y, z);
        return dev.nexora.core.fx.SkyMath.ambient(mc.theWorld.getLightFor(net.minecraft.world.EnumSkyBlock.SKY, pos),
                mc.theWorld.getLightFor(net.minecraft.world.EnumSkyBlock.BLOCK, pos), mc.theWorld.getWorldTime());
    }

    private static double lerp(double a, double b, float t) { return a + (b - a) * t; }

    @Override public int rainHeight(int blockX, int blockZ) {
        return mc.theWorld.getPrecipitationHeight(new BlockPos(blockX, 0, blockZ)).getY();
    }

    @Override public void begin(int layer) {
        textured = layer == RAIN || layer == SNOW;
        // Only the solid layer (the coins) writes depth, so its faces hide each other correctly.
        GlStateManager.depthMask(layer == SOLID);
        if (textured) {
            GlStateManager.enableTexture2D();
            mc.getTextureManager().bindTexture(layer == SNOW ? SNOW_TEXTURE : RAIN_TEXTURE);
        } else {
            GlStateManager.disableTexture2D();
        }
        Tessellator.getInstance().getWorldRenderer().begin(GL11.GL_QUADS,
                textured ? DefaultVertexFormats.POSITION_TEX_COLOR : DefaultVertexFormats.POSITION_COLOR);
    }

    @Override public void vertex(float vx, float vy, float vz, float u, float v, int argb) {
        WorldRenderer buffer = Tessellator.getInstance().getWorldRenderer();
        buffer.pos(vx + offsetX, vy + offsetY, vz + offsetZ);
        if (textured) buffer.tex(u, v);
        buffer.color(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24).endVertex();
    }

    @Override public void end() { Tessellator.getInstance().draw(); }
}
