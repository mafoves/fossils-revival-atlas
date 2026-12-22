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
import net.minecraft.util.Identifier;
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
    private static final Identifier SPYGLASS_SCOPE =
            new Identifier("minecraft", "textures/misc/spyglass_scope.png");
    private static long lastPhotoTime;
    private static boolean wasCDown;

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

            // Poll the actual GLFW device state instead of routing mouse buttons
            // through Minecraft KeyBinding. This avoids other mods/input mappings
            // swallowing the right mouse button before our zoom handler sees it.
            boolean focused = client.getWindow() != null && GLFW.glfwGetWindowAttrib(client.getWindow().getHandle(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;
            long handle = focused ? client.getWindow().getHandle() : 0L;
            boolean rightMouseDown = handle != 0L
                    && GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
            boolean cDown = handle != 0L
                    && GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_C) == GLFW.GLFW_PRESS;

            boolean hasCamera = client.player != null
                    && (client.player.getMainHandStack().isOf(FossilAtlasItems.CAMERA)
                    || client.player.getOffHandStack().isOf(FossilAtlasItems.CAMERA));

            CameraZoomState.setZooming(
                    rightMouseDown && hasCamera && client.currentScreen == null
            );

            // Rising-edge detection guarantees one photo per physical C press.
            if (cDown && !wasCDown && client.currentScreen == null) {
                if (hasCamera) {
                    takePhoto(client);
                } else if (client.player != null) {
                    client.player.sendMessage(Text.literal("Возьми фотоаппарат в руку!"), true);
                }
            }
            wasCDown = cDown;
        });

        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {
            if (!CameraZoomState.isZooming()) return;

            int width = drawContext.getScaledWindowWidth();
            int height = drawContext.getScaledWindowHeight();
            drawContext.drawTexture(
                    SPYGLASS_SCOPE,
                    0, 0, width, height,
                    0.0F, 0.0F, 256, 256, 256, 256
            );
        });
    }

    private static void takePhoto(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null
                || client.currentScreen != null) return;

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
            client.player.sendMessage(Text.literal("Не удалось сохранить снимок. Проверь журнал игры."), true);
            return;
        }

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
            if (!(entity instanceof LivingEntity living) || !FossilAtlas.isFossilCreature(entity)) {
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
