package dev.nexora.core;

/** The GLFW key codes the core needs. */
public final class Keys {
    public static final int ESCAPE = 256, ENTER = 257, BACKSPACE = 259, DELETE = 261,
            RIGHT = 262, LEFT = 263, DOWN = 264, UP = 265,
            LEFT_SHIFT = 340, RIGHT_SHIFT = 344, RIGHT_CONTROL = 345;

    public static String name(int k) {
        if (k < 0) return "None";
        if ((k >= 'A' && k <= 'Z') || (k >= '0' && k <= '9')) return String.valueOf((char) k);
        if (k >= 290 && k <= 314) return "F" + (k - 289);
        if (k >= 320 && k <= 329) return "Num " + (k - 320);
        switch (k) {
            case 32: return "Space"; case 258: return "Tab"; case 257: return "Enter"; case 259: return "Backspace";
            case 260: return "Insert"; case 261: return "Delete"; case 262: return "Right"; case 263: return "Left";
            case 264: return "Down"; case 265: return "Up"; case 340: return "L Shift"; case 344: return "R Shift";
            case 341: return "L Ctrl"; case 345: return "R Ctrl"; case 342: return "L Alt"; case 346: return "R Alt";
            default: return k < 127 ? String.valueOf((char) k) : "Key " + k;
        }
    }
}
