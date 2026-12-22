package ru.klamzy.fossilatlas.mixin;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.klamzy.fossilatlas.client.CameraZoomState;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(
            method = "getFov(Lnet/minecraft/client/render/Camera;FZ)D",
            at = @At("RETURN"),
            cancellable = true
    )
    private void fossilAtlas$applyCameraZoom(
            Camera camera,
            float tickDelta,
            boolean changingFov,
            CallbackInfoReturnable<Double> cir
    ) {
        // Do not change the separate projection used to render the item in the hand.
        if (changingFov && CameraZoomState.isZooming()) {
            cir.setReturnValue(cir.getReturnValue() * CameraZoomState.getFovMultiplier());
        }
    }
}
