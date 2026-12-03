package dev.nexora.fabric;

import dev.nexora.core.Keys;
import dev.nexora.core.Nexora;
import dev.nexora.core.gui.Widgets;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

/** Hosts a core UI (main window or HUD editor) inside a Minecraft screen. */
abstract class NexoraMcScreen extends Screen {
    protected final Nexora nx;
    protected final McCanvas canvas;
    private final Widgets ui;
    private long lastFrame = System.nanoTime();

    NexoraMcScreen(String title, Nexora nx, McCanvas canvas, Widgets ui) {
        super(Text.literal(title));
        this.nx = nx;
        this.canvas = canvas;
        this.ui = ui;
    }

    protected abstract float unit();
    protected abstract boolean wantsKeys();
    protected abstract void draw(float w, float h, float mouseX, float mouseY, float dt);
    protected abstract void wheel(float amount);
    protected abstract boolean isToggleKey(int key);

    /** Converts Minecraft's scaled coordinates to UI units. */
    private float toUnits(double v) { return (float) (v * client.getWindow().getScaleFactor() / unit()); }

    @Override public void render(DrawContext context, int mouseX, int mouseY, float tickDelta) {
        long now = System.nanoTime();
        float dt = (now - lastFrame) / 1e9f;
        lastFrame = now;
        float k = unit();
        canvas.begin(context, k);
        try {
            draw(client.getWindow().getFramebufferWidth() / k, client.getWindow().getFramebufferHeight() / k,
                    toUnits(mouseX), toUnits(mouseY), dt);
        } finally {
            canvas.end();
        }
    }

    @Override public void renderBackground(DrawContext context, int mouseX, int mouseY, float tickDelta) {
        if (nx.prefs.blur.value) context.applyBlur();
    }

    @Override public boolean mouseClicked(Click click, boolean doubled) {
        ui.mouseDown(toUnits(click.x()), toUnits(click.y()), click.button());
        return true;
    }

    @Override public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        ui.mouseDrag(toUnits(click.x()), toUnits(click.y()));
        return true;
    }

    @Override public boolean mouseReleased(Click click) {
        ui.mouseUp();
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        wheel((float) vertical);
        return true;
    }

    @Override public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (wantsKeys()) { ui.keyDown(key); return true; }
        if (key == Keys.ESCAPE || isToggleKey(key)) { close(); return true; }
        ui.keyDown(key);
        return true;
    }

    @Override public boolean charTyped(CharInput input) {
        ui.charTyped(input.codepoint());
        return true;
    }

    @Override public void removed() {
        ui.mouseUp();
        nx.config.save();
    }

    @Override public boolean shouldPause() { return false; }
}
