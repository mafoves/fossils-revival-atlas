package ru.klamzy.fossilatlas.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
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
                player.sendMessage(Text.literal("Нужна обычная бумага!"), true);
                return ActionResult.FAIL;
            }

            MinecraftClient client = MinecraftClient.getInstance();
            if (!PhotoGallery.capture(client)) {
                player.sendMessage(Text.literal("Не удалось сделать снимок. Попробуй ещё раз."), true);
                return ActionResult.FAIL;
            }

            player.sendMessage(Text.literal("Снимок сохранён в Fossil Atlas!"), true);
            return ActionResult.SUCCESS;
        });
    }
}
