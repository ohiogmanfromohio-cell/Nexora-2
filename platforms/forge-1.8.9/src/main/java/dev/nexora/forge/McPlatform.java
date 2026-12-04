package dev.nexora.forge;

import dev.nexora.core.Platform;
import dev.nexora.core.fx.SkyMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.EnumSkyBlock;
import org.lwjgl.input.Mouse;

/** Read-only view of the game. Nothing here changes gameplay or sends packets. */
final class McPlatform implements Platform {
    private final Minecraft mc = Minecraft.getMinecraft();
    private final long[] lastPress = new long[2];

    void pressed(int button) { lastPress[button] = System.currentTimeMillis(); }

    private boolean mouseHeld(int button) {
        return Mouse.isButtonDown(button) || System.currentTimeMillis() - lastPress[button] < 70;
    }

    @Override public String username() { return mc.getSession().getUsername(); }
    @Override public boolean inWorld() { return mc.theWorld != null && mc.thePlayer != null; }

    @Override public String session() {
        if (!inWorld()) return "Main menu";
        if (mc.isSingleplayer()) return "Singleplayer";
        return mc.getCurrentServerData() != null ? mc.getCurrentServerData().serverIP : "Multiplayer";
    }

    @Override public int fps() { return Minecraft.getDebugFPS(); }

    @Override public int ping() {
        if (mc.thePlayer == null || mc.getNetHandler() == null) return -1;
        NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
        return info == null ? -1 : info.getResponseTime();
    }

    @Override public double x() { return mc.thePlayer == null ? 0 : mc.thePlayer.posX; }
    @Override public double y() { return mc.thePlayer == null ? 0 : mc.thePlayer.posY; }
    @Override public double z() { return mc.thePlayer == null ? 0 : mc.thePlayer.posZ; }
    @Override public float yaw() { return mc.thePlayer == null ? 0 : mc.thePlayer.rotationYaw; }
    @Override public float pitch() { return mc.thePlayer == null ? 0 : mc.thePlayer.rotationPitch; }
    @Override public float health() { return mc.thePlayer == null ? 0 : mc.thePlayer.getHealth(); }
    @Override public boolean sprinting() { return mc.thePlayer != null && mc.thePlayer.isSprinting(); }
    @Override public boolean sneaking() { return mc.thePlayer != null && mc.thePlayer.isSneaking(); }

    @Override public boolean pressed(Input input) {
        GameSettings o = mc.gameSettings;
        switch (input) {
            case FORWARD: return o.keyBindForward.isKeyDown();
            case LEFT: return o.keyBindLeft.isKeyDown();
            case BACK: return o.keyBindBack.isKeyDown();
            case RIGHT: return o.keyBindRight.isKeyDown();
            case JUMP: return o.keyBindJump.isKeyDown();
            case SPRINT: return o.keyBindSprint.isKeyDown() || sprinting();
            case SNEAK: return o.keyBindSneak.isKeyDown();
            case ATTACK_BUTTON: return mouseHeld(0);
            case USE_BUTTON: return mouseHeld(1);
            default: return false;
        }
    }

    @Override public float ambient() {
        if (!inWorld()) return 1;
        BlockPos pos = new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY + mc.thePlayer.getEyeHeight(), mc.thePlayer.posZ);
        return SkyMath.ambient(mc.theWorld.getLightFor(EnumSkyBlock.SKY, pos), mc.theWorld.getLightFor(EnumSkyBlock.BLOCK, pos),
                mc.theWorld.getWorldTime());
    }

    @Override public boolean hasAttackCooldown() { return false; }

    @Override public int[] armorWear() {
        if (mc.thePlayer == null) return new int[0];
        int[] out = new int[4];
        for (int i = 0; i < 4; i++) {
            // armorInventory runs from the boots up to the helmet.
            net.minecraft.item.ItemStack piece = mc.thePlayer.inventory.armorInventory[3 - i];
            int max = piece == null ? 0 : piece.getMaxDamage();
            out[i] = piece == null ? -1 : max <= 0 ? 100 : Math.max(0, 100 - 100 * piece.getItemDamage() / max);
        }
        return out;
    }

    @Override public long worldTime() { return mc.theWorld == null ? -1 : mc.theWorld.getWorldTime(); }
    @Override public float rain() { return mc.theWorld == null ? 0 : mc.theWorld.getRainStrength(1f); }
    @Override public float fov() { return mc.gameSettings.fovSetting; }
    @Override public boolean overworld() { return mc.theWorld == null || mc.theWorld.provider.getDimensionId() == 0; }
    @Override public float attackCooldown() { return -1; }

    @Override public boolean isOnline(String name) {
        if (mc.getNetHandler() == null) return false;
        for (NetworkPlayerInfo info : mc.getNetHandler().getPlayerInfoMap()) {
            if (info.getGameProfile().getName().equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    @Override public void clickSound(final float level) {
        mc.getSoundHandler().playSound(new PositionedSound(new ResourceLocation("gui.button.press")) {
            {
                volume = level;
                pitch = 1.25f;
                attenuationType = ISound.AttenuationType.NONE;
            }
        });
    }

    @Override public void copy(String text) { GuiScreen.setClipboardString(text); }
    @Override public boolean supportsBlur() { return false; }
}
