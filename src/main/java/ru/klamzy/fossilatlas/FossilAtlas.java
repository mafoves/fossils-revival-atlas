package ru.klamzy.fossilatlas;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;

public final class FossilAtlas implements ModInitializer {
    public static final String MOD_ID = "fossil_atlas";
    public static final String FOSSIL_NAMESPACE = "fossil";

    @Override
    public void onInitialize() {
        FossilAtlasItems.register();

        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries ->
                entries.add(FossilAtlasItems.CAMERA));

        // Paper is consumed on the server only after the client sends a successful
        // entity interaction with the camera.
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient || !player.getStackInHand(hand).isOf(FossilAtlasItems.CAMERA)
                    || !isFossilCreature(entity)) {
                return ActionResult.PASS;
            }

            if (!player.getAbilities().creativeMode && !hasPhotoPaper(player)) {
                player.sendMessage(net.minecraft.text.Text.literal("Нужна обычная бумага!"), true);
                return ActionResult.FAIL;
            }

            if (!player.getAbilities().creativeMode) {
                consumePhotoPaper(player);
            }
            return ActionResult.SUCCESS;
        });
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
