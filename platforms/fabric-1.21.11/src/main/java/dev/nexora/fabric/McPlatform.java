package dev.nexora.fabric;

import dev.nexora.core.Platform;
import dev.nexora.core.fx.SkyMath;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.AttackIndicator;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.LightType;
import org.lwjgl.glfw.GLFW;

/** Read-only view of the game. Nothing here changes gameplay or sends packets. */
final class McPlatform implements Platform {
    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final InputHooks input;

    McPlatform(InputHooks input) { this.input = input; }

    public String username() { return mc.getSession().getUsername(); }
    public boolean inWorld() { return mc.world != null && mc.player != null; }

    public String session() {
        if (!inWorld()) return "Main menu";
        if (mc.isInSingleplayer()) return "Singleplayer";
        return mc.getCurrentServerEntry() != null ? mc.getCurrentServerEntry().address : "Multiplayer";
    }

    public int fps() { return mc.getCurrentFps(); }

    public int ping() {
        if (mc.player == null || mc.getNetworkHandler() == null) return -1;
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return e == null ? -1 : e.getLatency();
    }

    public double x() { return mc.player == null ? 0 : mc.player.getX(); }
    public double y() { return mc.player == null ? 0 : mc.player.getY(); }
    public double z() { return mc.player == null ? 0 : mc.player.getZ(); }
    public float yaw() { return mc.player == null ? 0 : mc.player.getYaw(); }
    public float pitch() { return mc.player == null ? 0 : mc.player.getPitch(); }
    public float health() { return mc.player == null ? 0 : mc.player.getHealth(); }
    public boolean sprinting() { return mc.player != null && mc.player.isSprinting(); }
    public boolean sneaking() { return mc.player != null && mc.player.isSneaking(); }

    public boolean pressed(Input in) {
        var o = mc.options;
        return switch (in) {
            case FORWARD -> o.forwardKey.isPressed();
            case LEFT -> o.leftKey.isPressed();
            case BACK -> o.backKey.isPressed();
            case RIGHT -> o.rightKey.isPressed();
            case JUMP -> o.jumpKey.isPressed();
            case SPRINT -> o.sprintKey.isPressed() || sprinting();
            case SNEAK -> o.sneakKey.isPressed();
            case ATTACK_BUTTON -> input.mouseHeld(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            case USE_BUTTON -> input.mouseHeld(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
        };
    }

    public float ambient() { return ambientAtPlayer(); }

    static float ambientAtPlayer() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return 1;
        BlockPos pos = BlockPos.ofFloored(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ());
        return SkyMath.ambient(mc.world.getLightLevel(LightType.SKY, pos), mc.world.getLightLevel(LightType.BLOCK, pos),
                mc.world.getTimeOfDay());
    }

    public boolean hasAttackCooldown() { return true; }

    public int[] armorWear() {
        if (mc.player == null) return new int[0];
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        int[] out = new int[4];
        for (int i = 0; i < 4; i++) {
            ItemStack piece = mc.player.getEquippedStack(slots[i]);
            int max = piece.getMaxDamage();
            out[i] = piece.isEmpty() ? -1 : max <= 0 ? 100 : Math.max(0, 100 - 100 * piece.getDamage() / max);
        }
        return out;
    }

    public long worldTime() { return mc.world == null ? -1 : mc.world.getTimeOfDay(); }

    public float rain() { return mc.world == null ? 0 : mc.world.getRainGradient(1); }

    public float fov() { return mc.options.getFov().getValue(); }

    public boolean overworld() { return mc.world == null || mc.world.getRegistryKey() == net.minecraft.world.World.OVERWORLD; }

    public float attackCooldown() {
        if (mc.player == null || mc.options.getAttackIndicator().getValue() != AttackIndicator.CROSSHAIR) return -1;
        float charge = mc.player.getAttackCooldownProgress(0);
        return charge < 1 ? charge : -1;
    }

    public boolean isOnline(String name) {
        return mc.getNetworkHandler() != null && mc.getNetworkHandler().getPlayerList().stream()
                .anyMatch(e -> e.getProfile().name().equalsIgnoreCase(name));
    }

    public void clickSound(float volume) {
        mc.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK.value(), 1.25f, volume));
    }

    public void copy(String text) { mc.keyboard.setClipboard(text); }
    public boolean supportsBlur() { return true; }
}
