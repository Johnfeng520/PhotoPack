package dev.photopack.mixin;

import dev.photopack.PhotoPackClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    // Run after the world and first-person hand, even when Exposure calls renderLevel directly.
    // Iris installs its output color-space pass at default injector order (1000).
    @Inject(method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V", at = @At("TAIL"),
            order = 1200, remap = false)
    private void photopack$drawLens(DeltaTracker timer, CallbackInfo ci) {
        PhotoPackClient.renderLens();
    }
}
