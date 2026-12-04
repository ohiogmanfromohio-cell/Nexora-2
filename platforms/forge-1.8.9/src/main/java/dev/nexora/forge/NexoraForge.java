package dev.nexora.forge;

import dev.nexora.core.LegacyKeys;
import dev.nexora.core.Nexora;
import dev.nexora.core.VideoOverrides;
import dev.nexora.core.fx.EliminationTracker;
import dev.nexora.core.fx.ScreenEffects;
import dev.nexora.core.fx.WeatherSuppressor;
import dev.nexora.core.fx.WorldEffects;
import dev.nexora.core.fx.WorldScene;
import dev.nexora.core.gui.CrosshairArt;
import dev.nexora.core.gui.NexoraScreen;
import dev.nexora.core.hud.HudEditor;
import dev.nexora.core.hud.HudRenderer;
import java.io.File;
import java.time.LocalDate;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.particle.EntityCrit2FX;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.particle.IParticleFactory;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.potion.Potion;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import org.lwjgl.opengl.GL11;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.world.World;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;

/**
 * Forge 1.8.9 entry point: wires events to the shared core. The only event ever cancelled is the
 * drawing of the vanilla crosshair, while a custom one replaces it.
 */
@Mod(modid = "nexora", name = "NEXORA", version = "0.6.7", clientSideOnly = true, acceptedMinecraftVersions = "[1.8.9]")
public final class NexoraForge {
    private static final Logger LOG = LogManager.getLogger("NEXORA");

    private final Minecraft mc = Minecraft.getMinecraft();
    private final McPlatform platform = new McPlatform();
    private final EliminationTracker eliminations = new EliminationTracker();
    private final WorldEffects.Self self = new WorldEffects.Self();

    private Nexora nx;
    private McCanvas canvas;
    private HudRenderer hud;
    private ScreenEffects screenFx;
    private WorldEffects worldFx;
    private WorldScene scene;
    private McWorld worldDraw;
    private CrosshairArt crosshair;
    private VideoOverrides video;
    private final WeatherSuppressor weather = new WeatherSuppressor();
    private NexoraScreen mainUi;
    private HudEditor editorUi;
    private NexoraGui mainGui, editorGui;
    private Object world;
    private long ticks, lastHudFrame = System.nanoTime();

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        nx = new Nexora(platform, new File(mc.mcDataDir, "config/nexora").toPath(), new Consumer<String>() {
            @Override public void accept(String message) { LOG.warn(message); }
        });
        canvas = new McCanvas();
        hud = new HudRenderer(nx);
        screenFx = new ScreenEffects(nx);
        worldFx = new WorldEffects(nx);
        scene = new WorldScene(nx, worldFx);
        worldDraw = new McWorld();
        crosshair = new CrosshairArt(nx);
        video = new VideoOverrides(nx, new McVideo(), new File(mc.mcDataDir, "config/nexora").toPath(), new Consumer<String>() {
            @Override public void accept(String message) { LOG.warn(message); }
        });
        mainUi = new NexoraScreen(nx, hud, new Runnable() {
            @Override public void run() { mc.displayGuiScreen(editorGui); }
        });
        editorUi = new HudEditor(nx, hud, new Runnable() {
            @Override public void run() { mc.displayGuiScreen(null); }
        });
        mainGui = new NexoraGui(nx, canvas, mainUi) {
            @Override protected float unit() { return baseUnit() * nx.prefs.scaleFactor(); }
            @Override protected boolean wantsKeys() { return mainUi.wantsKeys(); }
            @Override protected void wheel(float amount) { mainUi.scroll(amount); }
            @Override protected boolean isToggleKey(int key) { return key == nx.prefs.guiKey.key; }
            @Override protected void draw(float w, float h, float x, float y, float dt) { mainUi.render(canvas, w, h, x, y, dt); }
        };
        editorGui = new NexoraGui(nx, canvas, editorUi) {
            @Override protected float unit() { return baseUnit(); }
            @Override protected boolean wantsKeys() { return editorUi.wantsKeys(); }
            @Override protected void wheel(float amount) { editorUi.scroll(amount); }
            @Override protected boolean isToggleKey(int key) { return key == nx.prefs.editorKey.key; }
            @Override protected void draw(float w, float h, float x, float y, float dt) {
                editorUi.render(canvas, w, h, x, y, dt, System.currentTimeMillis());
            }
        };
        wrap(EnumParticleTypes.CRIT, new EntityCrit2FX.Factory(), WorldEffects.Vanilla.CRIT);
        wrap(EnumParticleTypes.CRIT_MAGIC, new EntityCrit2FX.MagicFactory(), WorldEffects.Vanilla.ENCHANTED_HIT);
        MinecraftForge.EVENT_BUS.register(this);
        Runtime.getRuntime().addShutdownHook(new Thread("nexora-shutdown") {
            @Override public void run() { nx.config.flush(); }
        });
        LOG.info("NEXORA initialised with " + nx.modules.all().size() + " modules, profile '" + nx.config.profile() + "'");
    }

    /** Puts NEXORA in front of a vanilla particle; the original is still made whenever NEXORA declines. */
    private void wrap(EnumParticleTypes type, final IParticleFactory original, final WorldEffects.Vanilla kind) {
        mc.effectRenderer.registerParticle(type.getParticleID(), new IParticleFactory() {
            @Override public EntityFX getEntityFX(int id, World level, double x, double y, double z,
                                                  double vx, double vy, double vz, int... extra) {
                if (worldFx.replaces(kind, x, y, z)) return null;
                return original.getEntityFX(id, level, x, y, z, vx, vy, vz, extra);
            }
        });
    }

    private float baseUnit() { return Math.max(1.25f, mc.displayHeight / 540f); }

    /** Water, lava and blindness fog are always left exactly as the game made them. */
    private boolean customFog(Block block, Entity viewer) {
        if (!nx.fog.active() || mc.theWorld == null) return false;
        if (block.getMaterial() == Material.water || block.getMaterial() == Material.lava) return false;
        return !(viewer instanceof EntityLivingBase && ((EntityLivingBase) viewer).isPotionActive(Potion.blindness));
    }

    /** Custom Fog's distance. The game has just set its own, which can only be brought closer. */
    @SubscribeEvent
    public void onFogDistance(EntityViewRenderEvent.RenderFogEvent event) {
        // Mode -1 is the sky pass, which keeps the game's own distances.
        if (event.fogMode < 0 || !customFog(event.block, event.entity)) return;
        nx.fog.conditions(event.entity.posY + event.entity.getEyeHeight(), mc.theWorld.getRainStrength(1f),
                mc.theWorld.getWorldTime(), System.currentTimeMillis() / 1000.0);
        float start = GL11.glGetFloat(GL11.GL_FOG_START), end = GL11.glGetFloat(GL11.GL_FOG_END);
        GlStateManager.setFogStart(nx.fog.start(start, end));
        GlStateManager.setFogEnd(nx.fog.end(end));
    }

    @SubscribeEvent
    public void onFogColor(EntityViewRenderEvent.FogColors event) {
        if (!customFog(event.block, event.entity)) return;
        nx.fog.conditions(event.entity.posY + event.entity.getEyeHeight(), mc.theWorld.getRainStrength(1f),
                mc.theWorld.getWorldTime(), System.currentTimeMillis() / 1000.0);
        float[] tinted = nx.fog.color(event.red, event.green, event.blue, platform.ambient());
        event.red = tinted[0];
        event.green = tinted[1];
        event.blue = tinted[2];
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        if (mc.currentScreen != null || mc.thePlayer == null || !Keyboard.getEventKeyState() || Keyboard.isRepeatEvent()) return;
        int key = LegacyKeys.toGlfw(Keyboard.getEventKey());
        if (key < 0) return;
        if (key == nx.prefs.guiKey.key) {
            mainUi.opened();
            mc.displayGuiScreen(mainGui);
        } else if (key == nx.prefs.editorKey.key) {
            mc.displayGuiScreen(editorGui);
        } else {
            nx.toggleByKey(key);
        }
    }

    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        if (!event.buttonstate || mc.currentScreen != null || (event.button != 0 && event.button != 1)) return;
        long now = System.currentTimeMillis();
        (event.button == 0 ? nx.leftClicks : nx.rightClicks).click(now);
        platform.pressed(event.button);
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        // Identity check skips the integrated server's copy of the player.
        if (event.entityPlayer != mc.thePlayer || mc.thePlayer.isSpectator() || !(event.target instanceof EntityLivingBase)) return;
        EntityLivingBase target = (EntityLivingBase) event.target;
        if (target.getHealth() <= 0) return;
        screenFx.hit(System.currentTimeMillis());
        eliminations.hit(target.getEntityId(), ticks);
        worldFx.hit(target.posX, target.posY + target.height * 0.6, target.posZ);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        ticks++;
        nx.config.stats.tick(System.nanoTime() / 1000000, LocalDate.now());
        nx.config.autosave(System.currentTimeMillis());
        if (ticks % 1200 == 0) nx.config.save();

        video.tick();

        if (mc.theWorld != world) {
            weather.forget();
            world = mc.theWorld;
            eliminations.clear();
            worldFx.clear();
        }
        EntityPlayerSP p = mc.thePlayer;
        if (mc.theWorld == null || p == null || mc.isGamePaused()) return;
        weather.tick(nx.modules.get("weather").enabled && !nx.effectsPaused(), rain(mc.theWorld));

        for (int id : eliminations.watched(ticks)) {
            Entity e = mc.theWorld.getEntityByID(id);
            if (e instanceof EntityLivingBase && eliminations.confirm(id, ((EntityLivingBase) e).getHealth() <= 0, ticks)) {
                worldFx.eliminated(e.posX, e.posY, e.posZ);
            }
        }

        self.x = p.posX; self.y = p.posY; self.z = p.posZ;
        self.vy = p.motionY;
        self.yaw = p.rotationYaw;
        self.onGround = p.onGround;
        self.swinging = p.isSwingInProgress;
        ItemStack held = p.getHeldItem();
        self.holdingSword = held != null && held.getItem() instanceof ItemSword;
        self.flying = p.capabilities.isFlying || p.isInWater() || p.isOnLadder() || p.ridingEntity != null;
        self.hidden = p.isSpectator() || p.isInvisible();
        worldFx.tick(self);
    }

    private static WeatherSuppressor.Rain rain(final WorldClient level) {
        return new WeatherSuppressor.Rain() {
            @Override public float get() { return level.getRainStrength(1f); }
            @Override public void set(float strength) { level.setRainStrength(strength); }
        };
    }

    @SubscribeEvent
    public void onBlockHighlight(net.minecraftforge.client.event.DrawBlockHighlightEvent event) {
        if (scene != null && scene.replacesBlockOutline()) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onWorldRender(RenderWorldLastEvent event) {
        worldDraw.render(scene, event.partialTicks, ticks);
    }

    private boolean ownCrosshair() {
        return mc.thePlayer != null && !mc.thePlayer.isSpectator() && mc.gameSettings.thirdPersonView == 0
                && !mc.gameSettings.showDebugInfo && crosshair.replacesVanilla();
    }

    @SubscribeEvent
    public void onCrosshair(RenderGameOverlayEvent.Pre event) {
        if (event.type == RenderGameOverlayEvent.ElementType.CROSSHAIRS && ownCrosshair()) event.setCanceled(true);
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        long nano = System.nanoTime();
        float dt = (nano - lastHudFrame) / 1e9f;
        lastHudFrame = nano;
        if (mc.thePlayer == null || mc.gameSettings.hideGUI
                || (nx.prefs.hideOnF3.value && mc.gameSettings.showDebugInfo) || mc.currentScreen == editorGui) return;
        float k = baseUnit();
        float w = mc.displayWidth / k, h = mc.displayHeight / k;
        long now = System.currentTimeMillis();
        canvas.begin(k);
        try {
            screenFx.render(canvas, w, h, now);
            if (mc.currentScreen != mainGui && ownCrosshair()) crosshair.render(canvas, w, h);
            if (mc.currentScreen != mainGui) hud.render(canvas, w, h, dt, now);
        } finally {
            canvas.end();
        }
    }
}
