package ru.klamzy.fossilatlas;

import net.minecraft.item.Item;

/**
 * A normal held camera item. Zoom is handled by the client FOV/scope overlay,
 * not SpyglassItem's special hand renderer, so the custom camera model remains visible.
 */
public final class CameraItem extends Item {
    public CameraItem(Settings settings) {
        super(settings);
    }
}
