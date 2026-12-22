package ru.klamzy.fossilatlas;

import net.minecraft.item.Item;
import net.minecraft.item.SpyglassItem;

/**
 * Camera body with vanilla spyglass use behaviour:
 * holding right mouse zooms in and shows the spyglass scope.
 */
public final class CameraItem extends SpyglassItem {
    public CameraItem(Item.Settings settings) {
        super(settings);
    }
}
