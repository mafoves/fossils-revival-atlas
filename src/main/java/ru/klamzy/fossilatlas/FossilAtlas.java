package ru.klamzy.fossilatlas;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.Optional;

public final class FossilAtlas implements ModInitializer {
    public static final String MOD_ID = "fossil_atlas";
    public static final String FOSSIL_NAMESPACE = "fossil";
    public static final double PHOTO_DISTANCE = 20.0;
    public static final Identifier TAKE_PHOTO_PACKET =
            new Identifier(MOD_ID, "take_photo");

    @Override
    public void onInitialize() {
        FossilAtlasItems.register();

        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries ->
                entries.add(FossilAtlasItems.CAMERA));

        ServerPlayNetworking.registerGlobalReceiver(TAKE_PHOTO_PACKET,
                (server, player, handler, buf, responseSender) -> {
                    int targetEntityId = buf.readVarInt();
                    server.execute(() -> handlePhotoRequest(player, targetEntityId));
                });
    }

    private static void handlePhotoRequest(ServerPlayerEntity player, int targetEntityId) {
        Entity target = player.getWorld().getEntityById(targetEntityId);
        if (!isValidPhotoTarget(player, target)) {
            player.sendMessage(Text.literal("Динозавр слишком далеко или закрыт препятствием."), true);
            return;
        }

        if (!player.getAbilities().creativeMode && !hasPhotoPaper(player)) {
            player.sendMessage(Text.literal("Нужна обычная бумага!"), true);
            return;
        }

        if (!player.getAbilities().creativeMode) {
            consumePhotoPaper(player);
        }
        player.sendMessage(Text.literal("Фотография сохранена в Fossil Atlas."), true);
    }

    private static boolean isValidPhotoTarget(ServerPlayerEntity player, Entity target) {
        boolean holdingCamera = player.getMainHandStack().isOf(FossilAtlasItems.CAMERA)
                || player.getOffHandStack().isOf(FossilAtlasItems.CAMERA);
        if (!holdingCamera || target == null || !isFossilCreature(target)
                || target.getWorld() != player.getWorld()) {
            return false;
        }

        // The client has already selected the creature with its centre-screen ray.
        // On the server, allow a little aiming movement between the key press and
        // packet processing, but keep a forward-view cone and an unobstructed ray.
        Vec3d eye = player.getCameraPosVec(1.0F);
        Vec3d toTarget = target.getBoundingBox().getCenter().subtract(eye);
        double distanceSquared = toTarget.lengthSquared();
        double maxDistance = PHOTO_DISTANCE + 2.0D;
        if (distanceSquared < 0.01D || distanceSquared > maxDistance * maxDistance) {
            return false;
        }

        Vec3d direction = player.getRotationVec(1.0F).normalize();
        if (direction.dotProduct(toTarget.normalize()) < 0.70D) {
            return false;
        }

        Vec3d end = eye.add(toTarget);
        Optional<Vec3d> entityHit = target.getBoundingBox().expand(0.75D).raycast(eye, end);
        if (entityHit.isEmpty()) return false;

        BlockHitResult blockHit = player.getWorld().raycast(new RaycastContext(
                eye, end,
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                player
        ));
        return blockHit.getType() == HitResult.Type.MISS
                || eye.squaredDistanceTo(entityHit.get())
                <= eye.squaredDistanceTo(blockHit.getPos()) + 0.01D;
    }

    public static boolean isFossilCreature(Entity entity) {
        if (entity == null) return false;
        Identifier id = Registries.ENTITY_TYPE.getId(entity.getType());
        return id != null && FOSSIL_NAMESPACE.equals(id.getNamespace());
    }

    public static boolean hasPhotoPaper(PlayerEntity player) {
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (player.getInventory().getStack(slot).isOf(Items.PAPER)) {
                return true;
            }
        }
        return player.getAbilities().creativeMode;
    }

    private static void consumePhotoPaper(PlayerEntity player) {
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(Items.PAPER)) {
                stack.decrement(1);
                player.getInventory().markDirty();
                return;
            }
        }
    }
}
