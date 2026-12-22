package ru.klamzy.fossilatlas.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.Registries;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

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
            if (world.isClient && entity instanceof LivingEntity) {
                Identifier id = Registries.ENTITY_TYPE.getId(entity.getType());
                if (id != null && FOSSIL_NAMESPACE.equals(id.getNamespace())) {
                    AtlasDiscovery.discover(MinecraftClient.getInstance(), id);
                }
            }
            return ActionResult.PASS;
        });
    }
}
