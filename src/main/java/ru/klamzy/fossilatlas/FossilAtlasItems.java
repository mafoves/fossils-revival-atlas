package ru.klamzy.fossilatlas;

import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class FossilAtlasItems {
    public static final Item CAMERA = Registry.register(
            Registries.ITEM,
            new Identifier(FossilAtlas.MOD_ID, "camera"),
            new Item(new Item.Settings().maxCount(1))
    );

    public static final Item PHOTO_PAPER = Registry.register(
            Registries.ITEM,
            new Identifier(FossilAtlas.MOD_ID, "photo_paper"),
            new Item(new Item.Settings())
    );

    private FossilAtlasItems() {}

    public static void register() {
        // Referencing the fields triggers their registration.
    }
}
