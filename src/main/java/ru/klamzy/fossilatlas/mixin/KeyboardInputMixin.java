package ru.klamzy.fossilatlas.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Keyboard;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.klamzy.fossilatlas.client.FossilAtlasClient;

@Mixin(Keyboard.class)
public abstract class KeyboardInputMixin {
    @Inject(method = "onKey", at = @At("HEAD"))
    private void fossilAtlas$onKey(
            long window,
            int key,
            int scancode,
            int action,
            int modifiers,
            CallbackInfo ci
    ) {
        if (key != GLFW.GLFW_KEY_C || action != GLFW.GLFW_PRESS) return;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.getWindow() == null
                || client.getWindow().getHandle() != window
                || client.currentScreen != null) {
            return;
        }

        FossilAtlasClient.handlePhotoKey(client);
    }
}
