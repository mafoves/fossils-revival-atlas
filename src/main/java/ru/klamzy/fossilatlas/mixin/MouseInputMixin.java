package ru.klamzy.fossilatlas.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.klamzy.fossilatlas.client.CameraZoomState;

@Mixin(Mouse.class)
public abstract class MouseInputMixin {
    @Inject(method = "onMouseButton", at = @At("HEAD"))
    private void fossilAtlas$onMouseButton(
            long window,
            int button,
            int action,
            int modifiers,
            CallbackInfo ci
    ) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) return;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getWindow() == null || client.getWindow().getHandle() != window) {
            return;
        }

        if (client.currentScreen != null || client.player == null) {
            CameraZoomState.setRightMouseDown(false);
            return;
        }

        if (action == GLFW.GLFW_PRESS) {
            CameraZoomState.setRightMouseDown(true);
        } else if (action == GLFW.GLFW_RELEASE) {
            CameraZoomState.setRightMouseDown(false);
        }
    }
}
