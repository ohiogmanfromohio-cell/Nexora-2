package dev.nexora.fabric;

import java.util.function.IntConsumer;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWKeyCallback;
import org.lwjgl.glfw.GLFWMouseButtonCallback;

/**
 * Observes raw GLFW events. Minecraft's own callback always runs first and receives every event
 * unchanged; NEXORA only listens, so no input is generated, altered or swallowed.
 */
final class InputHooks {
    private final long[] lastPress = new long[2];
    private long window;
    private GLFWKeyCallback previousKey;
    private GLFWMouseButtonCallback previousMouse;

    /** @param gameKey keys pressed while no screen is open
     *  @param gameClick mouse buttons pressed while no screen is open */
    void install(IntConsumer gameKey, IntConsumer gameClick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        window = GLFW.glfwGetCurrentContext();
        previousKey = GLFW.glfwSetKeyCallback(window, (w, key, scancode, action, mods) -> {
            // Sample before Minecraft handles the event, so a key that closes a screen cannot reopen it.
            boolean inGame = mc.currentScreen == null && mc.player != null;
            if (previousKey != null) previousKey.invoke(w, key, scancode, action, mods);
            if (inGame && action == GLFW.GLFW_PRESS && mc.currentScreen == null) gameKey.accept(key);
        });
        previousMouse = GLFW.glfwSetMouseButtonCallback(window, (w, button, action, mods) -> {
            boolean inGame = mc.currentScreen == null && mc.player != null;
            if (previousMouse != null) previousMouse.invoke(w, button, action, mods);
            if (inGame && action == GLFW.GLFW_PRESS && (button == 0 || button == 1)) {
                lastPress[button] = System.currentTimeMillis();
                gameClick.accept(button);
            }
        });
    }

    boolean mouseHeld(int button) {
        if (window == 0) return false;
        // The short latch keeps very quick clicks visible for at least a few frames.
        return GLFW.glfwGetMouseButton(window, button) == GLFW.GLFW_PRESS
                || System.currentTimeMillis() - lastPress[button] < 70;
    }
}
