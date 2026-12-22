package ru.klamzy.fossilatlas.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.lwjgl.glfw.GLFW;
import ru.klamzy.fossilatlas.FossilAtlas;
import ru.klamzy.fossilatlas.FossilAtlasItems;

import java.util.Optional;

public final class FossilAtlasClient implements ClientModInitializer {
    public static final String FOSSIL_NAMESPACE = "fossil";
    private static final long PHOTO_COOLDOWN_MS = 650L;
    private static long lastPhotoTime;

    @Override
    public void onInitializeClient() {
        KeyBinding atlasKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.fossil_atlas.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_J,
                "category.fossil_atlas"
        ));

        CameraZoomState.reset();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            AtlasDiscovery.scanNearby(client);
            if (client.player != null && client.player.age % 20 == 0) {
                AtlasQuests.scan(client);
            }

            while (atlasKey.wasPressed()) {
                if (client.currentScreen instanceof AtlasScreen screen) {
                    if (!screen.isSearchFocused()) {
                        client.setScreen(null);
                    }
                } else if (client.currentScreen == null) {
                    client.setScreen(new AtlasScreen());
                }
            }

            boolean focused = client.getWindow() != null
                    && GLFW.glfwGetWindowAttrib(
                    client.getWindow().getHandle(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;

            boolean hasCamera = client.player != null
                    && (client.player.getMainHandStack().isOf(FossilAtlasItems.CAMERA)
                    || client.player.getOffHandStack().isOf(FossilAtlasItems.CAMERA));

            boolean rightMouseDown = focused
                    && GLFW.glfwGetMouseButton(client.getWindow().getHandle(),
                    GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
            CameraZoomState.setRightMouseDown(rightMouseDown);

            CameraZoomState.setZooming(
                    focused && rightMouseDown && hasCamera && client.currentScreen == null
            );
        });

        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {
            MinecraftClient game = MinecraftClient.getInstance();

            // The quest tracker belongs to the in-game HUD, not the J-key atlas.
            // Keep it visible throughout a world session, including while using
            // vanilla inventory screens, but never draw it over the atlas itself.
            if (game.player != null && game.world != null
                    && !(game.currentScreen instanceof AtlasScreen)) {
                AtlasQuestHud.render(game, drawContext);
            }

            if (!CameraZoomState.isZooming()) return;

            int centerX = drawContext.getScaledWindowWidth() / 2;
            int centerY = drawContext.getScaledWindowHeight() / 2;
            int color = 0xE6F0D8B8;
            // Small focus brackets stay sharp at any GUI scale; no stretched
            // 256px spyglass texture is drawn over the entire game view.
            drawContext.fill(centerX - 13, centerY - 13, centerX - 5, centerY - 12, color);
            drawContext.fill(centerX - 13, centerY - 13, centerX - 12, centerY - 5, color);
            drawContext.fill(centerX + 5, centerY - 13, centerX + 13, centerY - 12, color);
            drawContext.fill(centerX + 12, centerY - 13, centerX + 13, centerY - 5, color);
            drawContext.fill(centerX - 13, centerY + 12, centerX - 5, centerY + 13, color);
            drawContext.fill(centerX - 13, centerY + 5, centerX - 12, centerY + 13, color);
            drawContext.fill(centerX + 5, centerY + 12, centerX + 13, centerY + 13, color);
            drawContext.fill(centerX + 12, centerY + 5, centerX + 13, centerY + 13, color);
        });
    }

    /**
     * Called by the Keyboard input mixin on the initial C key-down event.
     * Using the input callback avoids polling GLFW once per client tick.
     */
    public static void handlePhotoKey(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null
                || client.currentScreen != null) return;

        boolean hasCamera = client.player.getMainHandStack().isOf(FossilAtlasItems.CAMERA)
                || client.player.getOffHandStack().isOf(FossilAtlasItems.CAMERA);
        if (!hasCamera) {
            client.player.sendMessage(Text.literal("Возьми фотоаппарат в руку!"), true);
            return;
        }

        takePhoto(client);
    }

    private static void takePhoto(MinecraftClient client) {
        long now = System.currentTimeMillis();
        if (now - lastPhotoTime < PHOTO_COOLDOWN_MS) return;

        if (!FossilAtlas.hasPhotoPaper(client.player)) {
            client.player.sendMessage(Text.literal("Нужна обычная бумага!"), true);
            return;
        }

        LivingEntity target = findTarget(client);
        if (target == null) {
            client.player.sendMessage(
                    Text.literal("Наведи фотоаппарат на динозавра в пределах 20 блоков."), true);
            return;
        }

        if (!PhotoGallery.capture(client, target)) {
            client.player.sendMessage(
                    Text.literal("Не удалось сохранить снимок. Проверь журнал игры."), true);
            return;
        }

        AtlasQuests.onPhotoTaken(client);
        ClientPlayNetworking.send(FossilAtlas.TAKE_PHOTO_PACKET,
                PacketByteBufs.create().writeVarInt(target.getId()));

        lastPhotoTime = now;
        client.player.sendMessage(
                Text.literal("Снимок: " + PhotoGallery.speciesName(target)), true);
    }

    /**
     * Finds the nearest Fossils creature intersected by the player's centre
     * view ray. The ray is clipped at the first solid block and capped at 20 blocks.
     */
    private static LivingEntity findTarget(MinecraftClient client) {
        Vec3d start = client.player.getCameraPosVec(1.0F);
        Vec3d direction = client.player.getRotationVec(1.0F).normalize();
        Vec3d end = start.add(direction.multiply(FossilAtlas.PHOTO_DISTANCE));

        BlockHitResult blockHit = client.world.raycast(new RaycastContext(
                start, end,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                client.player
        ));
        if (blockHit.getType() != HitResult.Type.MISS) {
            end = blockHit.getPos();
        }

        Box searchArea = client.player.getBoundingBox()
                .stretch(direction.multiply(FossilAtlas.PHOTO_DISTANCE))
                .expand(1.0);

        LivingEntity bestTarget = null;
        double bestDistance = Double.MAX_VALUE;
        for (Entity entity : client.world.getOtherEntities(client.player, searchArea)) {
            if (!(entity instanceof LivingEntity living)
                    || !FossilAtlas.isFossilCreature(entity)) {
                continue;
            }

            Optional<Vec3d> hit = entity.getBoundingBox().expand(0.25).raycast(start, end);
            if (hit.isEmpty()) continue;

            double distance = start.squaredDistanceTo(hit.get());
            if (distance < bestDistance
                    && distance <= FossilAtlas.PHOTO_DISTANCE * FossilAtlas.PHOTO_DISTANCE) {
                bestDistance = distance;
                bestTarget = living;
            }
        }
        return bestTarget;
    }
}
