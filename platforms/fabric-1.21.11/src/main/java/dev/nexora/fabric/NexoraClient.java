package dev.nexora.fabric;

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
import java.time.LocalDate;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.world.ClientWorld;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.particle.DamageParticle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.particle.SweepAttackParticle;
import net.minecraft.entity.effect.StatusEffects;
import org.joml.Vector4f;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import java.util.function.Function;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Entry point: wires Fabric events to the Minecraft-independent core. */
public final class NexoraClient implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("NEXORA");

    private static Nexora fogRules;

    /** The elytra hook asks this: draw the elytra model on you, or leave it to NEXORA's wings? */
    public static boolean hideOwnElytra(int playerId) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (fogRules == null || mc.player == null) return false;
        return playerId == mc.player.getId() && fogRules.wingsReplaceElytra();
    }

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
    private NexoraMcScreen mainScreen, editorScreen;
    private final EliminationTracker eliminations = new EliminationTracker();
    private final WorldEffects.Self self = new WorldEffects.Self();
    private final InputHooks input = new InputHooks();
    private Object world;
    private long ticks, lastHudFrame = System.nanoTime();

    @Override public void onInitializeClient() {
        wrap(ParticleTypes.CRIT, DamageParticle.Factory::new, WorldEffects.Vanilla.CRIT);
        wrap(ParticleTypes.ENCHANTED_HIT, DamageParticle.EnchantedHitFactory::new, WorldEffects.Vanilla.ENCHANTED_HIT);
        wrap(ParticleTypes.DAMAGE_INDICATOR, DamageParticle.DefaultFactory::new, WorldEffects.Vanilla.DAMAGE_HEART);
        wrap(ParticleTypes.SWEEP_ATTACK, SweepAttackParticle.Factory::new, WorldEffects.Vanilla.SWEEP);
        ClientLifecycleEvents.CLIENT_STARTED.register(this::start);
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> { if (nx != null) nx.config.flush(); });
        HudElementRegistry.addLast(Identifier.of("nexora", "hud"), (context, tickCounter) -> renderHud(context));
        // Block Outline draws the highlight itself, so the game's own is skipped while it is on.
        WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> !(nx != null && scene.replacesBlockOutline()));
        WorldRenderEvents.END_MAIN.register(context -> {
            if (nx != null) worldDraw.render(scene, context, ticks);
        });
        // The vanilla crosshair is only skipped while a custom one is being drawn in its place.
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (context, tickCounter) -> {
            if (ownCrosshair()) drawCrosshair(context);
            else vanilla.render(context, tickCounter);
        });
        AttackEntityCallback.EVENT.register((player, w, hand, entity, hitResult) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (nx != null && w.isClient() && player == mc.player && !player.isSpectator()) onAttack(entity);
            return ActionResult.PASS; // observe only
        });
    }

    /**
     * Custom Fog, called by the fog mixin. Changes the colour in place and the {start, end} range, and
     * returns false to leave the game's fog exactly as it is. Water, lava, powder snow, blindness and
     * darkness are always left alone.
     */
    public static boolean fog(Vector4f color, float[] range) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (fogRules == null || mc.player == null || mc.world == null || !fogRules.fog.active()) return false;
        String inside = mc.gameRenderer.getCamera().getSubmersionType().name();
        if (inside.equals("WATER") || inside.equals("LAVA") || inside.equals("POWDER_SNOW")) return false;
        if (mc.player.hasStatusEffect(StatusEffects.BLINDNESS) || mc.player.hasStatusEffect(StatusEffects.DARKNESS))
            return false;
        fogRules.fog.conditions(mc.player.getEyeY(), mc.world.getRainGradient(1),
                mc.world.getTimeOfDay(), System.currentTimeMillis() / 1000.0);
        float[] tinted = fogRules.fog.color(color.x, color.y, color.z, McPlatform.ambientAtPlayer());
        color.set(tinted[0], tinted[1], tinted[2], color.w);
        float end = range[1];
        range[1] = fogRules.fog.end(end);
        range[0] = fogRules.fog.start(range[0], end);
        return true;
    }

    /** Puts NEXORA in front of a vanilla particle; the original is still made whenever NEXORA declines. */
    private void wrap(SimpleParticleType type, Function<SpriteProvider, ParticleFactory<SimpleParticleType>> vanilla,
                      WorldEffects.Vanilla kind) {
        ParticleFactoryRegistry.getInstance().register(type, sprites -> {
            ParticleFactory<SimpleParticleType> original = vanilla.apply(sprites);
            return (parameters, level, x, y, z, vx, vy, vz, random) ->
                    worldFx != null && worldFx.replaces(kind, x, y, z) ? null
                            : original.createParticle(parameters, level, x, y, z, vx, vy, vz, random);
        });
    }

    private void start(MinecraftClient mc) {
        nx = new Nexora(new McPlatform(input), FabricLoader.getInstance().getConfigDir().resolve("nexora"), LOG::warn);
        fogRules = nx;
        canvas = new McCanvas();
        hud = new HudRenderer(nx);
        screenFx = new ScreenEffects(nx);
        worldFx = new WorldEffects(nx);
        scene = new WorldScene(nx, worldFx);
        worldDraw = new McWorld();
        crosshair = new CrosshairArt(nx);
        video = new VideoOverrides(nx, new McVideo(), FabricLoader.getInstance().getConfigDir().resolve("nexora"), LOG::warn);
        mainUi = new NexoraScreen(nx, hud, this::openEditor);
        editorUi = new HudEditor(nx, hud, () -> mc.setScreen(null));
        mainScreen = new NexoraMcScreen("NEXORA", nx, canvas, mainUi) {
            protected float unit() { return baseUnit() * nx.prefs.scaleFactor(); }
            protected boolean wantsKeys() { return mainUi.wantsKeys(); }
            protected void wheel(float a) { mainUi.scroll(a); }
            protected boolean isToggleKey(int key) { return key == nx.prefs.guiKey.key; }
            protected void draw(float w, float h, float x, float y, float dt) { mainUi.render(canvas, w, h, x, y, dt); }
        };
        editorScreen = new NexoraMcScreen("NEXORA HUD Editor", nx, canvas, editorUi) {
            protected float unit() { return baseUnit(); }
            protected boolean wantsKeys() { return editorUi.wantsKeys(); }
            protected void wheel(float a) { editorUi.scroll(a); }
            protected boolean isToggleKey(int key) { return key == nx.prefs.editorKey.key; }
            protected void draw(float w, float h, float x, float y, float dt) {
                editorUi.render(canvas, w, h, x, y, dt, System.currentTimeMillis());
            }
            @Override public void renderBackground(DrawContext c, int x, int y, float d) { /* keep the world sharp while editing */ }
        };
        input.install(this::onKey, button ->
                (button == 0 ? nx.leftClicks : nx.rightClicks).click(System.currentTimeMillis()));
        LOG.info("NEXORA initialised with {} modules, profile '{}'", nx.modules.all().size(), nx.config.profile());
    }

    /** Physical pixels per UI unit, chosen from the window height. */
    private static float baseUnit() {
        return Math.max(1.25f, MinecraftClient.getInstance().getWindow().getFramebufferHeight() / 540f);
    }

    private void onKey(int key) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (key < 0) return;
        if (key == nx.prefs.guiKey.key) {
            canvas.invalidate();
            mainUi.opened();
            mc.setScreen(mainScreen);
        } else if (key == nx.prefs.editorKey.key) {
            openEditor();
        } else {
            nx.toggleByKey(key);
        }
    }

    private void openEditor() {
        canvas.invalidate();
        MinecraftClient.getInstance().setScreen(editorScreen);
    }

    private void onAttack(Entity target) {
        if (!(target instanceof LivingEntity living) || living.isDead()) return;
        screenFx.hit(System.currentTimeMillis());
        eliminations.hit(target.getId(), ticks);
        worldFx.hit(target.getX(), target.getBodyY(0.6), target.getZ());
    }

    private void tick(MinecraftClient mc) {
        if (nx == null) return;
        ticks++;
        long now = System.currentTimeMillis();
        nx.config.stats.tick(System.nanoTime() / 1_000_000, LocalDate.now());
        nx.config.autosave(now);
        if (ticks % 1200 == 0) nx.config.save(); // keeps play statistics current

        video.tick();

        if (mc.world != world) { world = mc.world; eliminations.clear(); worldFx.clear(); weather.forget(); }
        var p = mc.player;
        if (mc.world == null || p == null || mc.isPaused()) return;
        weather.tick(nx.modules.get("weather").enabled && !nx.effectsPaused(), rain(mc.world));

        for (int id : eliminations.watched(ticks)) {
            if (mc.world.getEntityById(id) instanceof LivingEntity e && eliminations.confirm(id, e.isDead(), ticks))
                worldFx.eliminated(e.getX(), e.getY(), e.getZ());
        }

        self.x = p.getX(); self.y = p.getY(); self.z = p.getZ();
        self.vy = p.getVelocity().y;
        self.yaw = p.getYaw();
        self.onGround = p.isOnGround();
        self.swinging = p.handSwinging;
        self.holdingSword = p.getMainHandStack().isIn(ItemTags.SWORDS);
        self.flying = p.getAbilities().flying || p.isGliding() || p.isTouchingWater() || p.hasVehicle();
        self.hidden = p.isSpectator() || p.isInvisible();
        worldFx.tick(self);
    }

    private static WeatherSuppressor.Rain rain(ClientWorld level) {
        return new WeatherSuppressor.Rain() {
            public float get() { return level.getRainGradient(1); }
            public void set(float strength) { level.setRainGradient(strength); }
        };
    }

    private boolean ownCrosshair() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return nx != null && mc.player != null && !mc.player.isSpectator() && mc.options.getPerspective().isFirstPerson()
                && !mc.getDebugHud().shouldShowDebugHud() && crosshair.replacesVanilla();
    }

    private void drawCrosshair(DrawContext context) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.currentScreen == mainScreen || mc.currentScreen == editorScreen) return;
        float k = baseUnit();
        canvas.begin(context, k);
        try {
            crosshair.render(canvas, mc.getWindow().getFramebufferWidth() / k, mc.getWindow().getFramebufferHeight() / k);
        } finally {
            canvas.end();
        }
    }

    private void renderHud(DrawContext context) {
        long nano = System.nanoTime();
        float dt = (nano - lastHudFrame) / 1e9f;
        lastHudFrame = nano;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (nx == null || mc.player == null || mc.options.hudHidden
                || (nx.prefs.hideOnF3.value && mc.getDebugHud().shouldShowDebugHud()) || mc.currentScreen == editorScreen) return;
        float k = baseUnit();
        float w = mc.getWindow().getFramebufferWidth() / k, h = mc.getWindow().getFramebufferHeight() / k;
        long now = System.currentTimeMillis();
        canvas.begin(context, k);
        try {
            screenFx.render(canvas, w, h, now);
            if (mc.currentScreen != mainScreen) hud.render(canvas, w, h, dt, now);
        } finally {
            canvas.end();
        }
    }
}
