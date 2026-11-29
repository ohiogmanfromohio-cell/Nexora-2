package dev.nexora.core;

/**
 * Translates LWJGL 2 key codes (Minecraft 1.12.2 and older) into the GLFW codes the core uses,
 * so keybinds in a config file mean the same key on every supported version.
 */
public final class LegacyKeys {
    private static final int[] TABLE = new int[256];

    private static void row(int firstLwjgl, String chars) {
        for (int i = 0; i < chars.length(); i++) TABLE[firstLwjgl + i] = chars.charAt(i);
    }
    private static void map(int lwjgl, int glfw) { TABLE[lwjgl] = glfw; }

    static {
        java.util.Arrays.fill(TABLE, -1);
        row(2, "1234567890-=");
        row(16, "QWERTYUIOP[]");
        row(30, "ASDFGHJKL;'`");
        row(43, "\\ZXCVBNM,./");
        map(1, 256); map(14, 259); map(15, 258); map(28, 257);
        map(29, 341); map(42, 340); map(54, 344); map(157, 345); map(56, 342); map(184, 346);
        map(57, 32); map(58, 280); map(69, 282); map(70, 281);
        for (int i = 0; i < 10; i++) map(59 + i, 290 + i);
        map(87, 300); map(88, 301);
        int[] pad = {82, 79, 80, 81, 75, 76, 77, 71, 72, 73};
        for (int i = 0; i < pad.length; i++) map(pad[i], 320 + i);
        map(83, 330); map(181, 331); map(55, 332); map(74, 333); map(78, 334); map(156, 335);
        map(200, 265); map(208, 264); map(203, 263); map(205, 262);
        map(199, 268); map(207, 269); map(201, 266); map(209, 267); map(210, 260); map(211, 261);
    }

    /** Returns -1 for keys without a mapping. */
    public static int toGlfw(int lwjgl) { return lwjgl >= 0 && lwjgl < TABLE.length ? TABLE[lwjgl] : -1; }
}
