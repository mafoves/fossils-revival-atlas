package ru.klamzy.fossilatlas.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import ru.klamzy.fossilatlas.FossilAtlas;
import ru.klamzy.fossilatlas.FossilAtlasItems;

public final class FossilAtlasClient implements ClientModInitializer {
    public static final String FOSSIL_NAMESPACE = "fossil";

    @Override
    public void onInitializeClient() {
        KeyBinding atlasKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.fossil_atlas.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_J,
                "category.fossil_atlas"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            AtlasDiscovery.scanNearby(client);
            while (atlasKey.wasPressed()) {
                if (client.currentScreen instanceof AtlasScreen screen) {
                    if (!screen.isSearchFocused()) {
                        client.setScreen(null);
                    }
                } else if (client.currentScreen == null) {
                    client.setScreen(new AtlasScreen());
                }
            }
        });

        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!world.isClient || !player.getStackInHand(hand).isOf(FossilAtlasItems.CAMERA)
                    || !(entity instanceof LivingEntity) || !FossilAtlas.isFossilCreature(entity)) {
                return ActionResult.PASS;
            }

            if (!FossilAtlas.hasPhotoPaper(player)) {
                player.sendMessage(Text.literal("Нужна фотобумага!"), true);
                return ActionResult.FAIL;
            }

            MinecraftClient client = MinecraftClient.getInstance();
            String fileName = "fossil-atlas-photo-" + System.currentTimeMillis();
            ScreenshotRecorder.saveScreenshot(client.runDirectory, fileName, client.getFramebuffer(), message ->
                    client.execute(() -> {
                        if (client.inGameHud != null) {
                            client.inGameHud.getChatHud().addMessage(message);
                        }
                    }));
            player.sendMessage(Text.literal("Снимок добавлен в Fossil Atlas!"), true);
            return ActionResult.SUCCESS;
        });
    }
}
