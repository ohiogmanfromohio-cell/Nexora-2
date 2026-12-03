package dev.nexora.fabric.mixin;

import dev.nexora.fabric.NexoraClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.ElytraFeatureRenderer;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wings can stand in for your own elytra. The elytra model is skipped for you only, and only while
 * NEXORA's wings are being drawn on you. Optional: if the game changes, the elytra simply stays.
 */
@Mixin(ElytraFeatureRenderer.class)
public abstract class ElytraMixin {
    @Inject(
            method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/client/render/entity/state/BipedEntityRenderState;FF)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void nexora$elytra(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                               BipedEntityRenderState state, float limbAngle, float limbDistance, CallbackInfo ci) {
        if (state instanceof PlayerEntityRenderState player && NexoraClient.hideOwnElytra(player.id)) ci.cancel();
    }
}
