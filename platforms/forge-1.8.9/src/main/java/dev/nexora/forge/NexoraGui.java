package dev.nexora.forge;

import dev.nexora.core.Keys;
import dev.nexora.core.LegacyKeys;
import dev.nexora.core.Nexora;
import dev.nexora.core.gui.Widgets;
import java.io.IOException;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Hosts a core UI (main window or HUD editor) inside a 1.8.9 screen. */
abstract class NexoraGui extends GuiScreen {
    protected final Nexora nx;
    protected final McCanvas canvas;
    private final Widgets ui;
    private long lastFrame = System.nanoTime();

    NexoraGui(Nexora nx, McCanvas canvas, Widgets ui) {
        this.nx = nx;
        this.canvas = canvas;
        this.ui = ui;
    }

    protected abstract float unit();
    protected abstract boolean wantsKeys();
    protected abstract void draw(float w, float h, float mouseX, float mouseY, float dt);
    protected abstract void wheel(float amount);
    protected abstract boolean isToggleKey(int key);

    // Raw window pixels give exact positions at any GUI Scale. LWJGL's origin is bottom-left.
    private float cursorX() { return Mouse.getX() / unit(); }
    private float cursorY() { return (mc.displayHeight - Mouse.getY() - 1) / unit(); }

    @Override public void initGui() { Keyboard.enableRepeatEvents(true); }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long now = System.nanoTime();
        float dt = (now - lastFrame) / 1e9f;
        lastFrame = now;
        float k = unit();
        canvas.begin(k);
        try {
            draw(mc.displayWidth / k, mc.displayHeight / k, cursorX(), cursorY(), dt);
        } finally {
            canvas.end();
        }
    }

    @Override protected void mouseClicked(int x, int y, int button) throws IOException {
        ui.mouseDown(cursorX(), cursorY(), button);
    }

    @Override protected void mouseClickMove(int x, int y, int button, long since) {
        ui.mouseDrag(cursorX(), cursorY());
    }

    @Override protected void mouseReleased(int x, int y, int state) { ui.mouseUp(); }

    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int delta = Mouse.getEventDWheel();
        if (delta != 0) wheel(Math.signum(delta));
    }

    @Override protected void keyTyped(char typed, int code) throws IOException {
        int key = LegacyKeys.toGlfw(code);
        if (wantsKeys()) {
            ui.keyDown(key);
            if (typed >= 32 && typed != 127) ui.charTyped(typed);
            return;
        }
        if (key == Keys.ESCAPE || (key >= 0 && isToggleKey(key))) {
            mc.displayGuiScreen(null);
            return;
        }
        ui.keyDown(key);
    }

    @Override public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        ui.mouseUp();
        nx.config.save();
    }

    @Override public boolean doesGuiPauseGame() { return false; }
}
