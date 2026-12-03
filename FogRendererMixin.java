package dev.nexora.fabric.mixin;

import dev.nexora.fabric.NexoraClient;
import net.minecraft.client.render.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * Custom Fog. The game works out its fog each frame and writes the numbers to the graphics card; this
 * adjusts them just before they are written. It is optional: if the game changes, nothing happens and
 * the NEXORA menu says the hook did not connect.
 */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    @ModifyArgs(
            method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/render/fog/FogRenderer;applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"),
            require = 0)
    private void nexora$fog(Args args) {
        // Order: buffer, position, colour, environmental start and end, then the other distances.
        Vector4f color = args.get(2);
        float start = args.get(3);
        float end = args.get(4);
        float[] range = {start, end};
        if (NexoraClient.fog(color, range)) {
            args.set(3, range[0]);
            args.set(4, range[1]);
        }
    }
}
