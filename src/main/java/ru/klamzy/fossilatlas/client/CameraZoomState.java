package ru.klamzy.fossilatlas.client;

/** Client-side state shared by input handling, HUD overlay and the FOV mixin. */
public final class CameraZoomState {
    private static volatile boolean zooming;

    private CameraZoomState() {}

    public static boolean isZooming() {
        return zooming;
    }

    public static void setZooming(boolean value) {
        zooming = value;
    }
}
