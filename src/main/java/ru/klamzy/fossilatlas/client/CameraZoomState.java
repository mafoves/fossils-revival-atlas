package ru.klamzy.fossilatlas.client;

/** Input and render state for the camera's hold-to-zoom action. */
public final class CameraZoomState {
    private static volatile boolean rightMouseDown;
    private static volatile boolean zooming;
    private static volatile float zoomProgress;

    private CameraZoomState() {}

    public static boolean isRightMouseDown() {
        return rightMouseDown;
    }

    public static void setRightMouseDown(boolean value) {
        rightMouseDown = value;
    }

    /**
     * Eases the zoom in and out instead of snapping the projection instantly.
     * The final FOV multiplier is 0.42 (about 2.4x magnification).
     */
    public static void setZooming(boolean value) {
        zooming = value;
        float target = value ? 1.0F : 0.0F;
        zoomProgress += (target - zoomProgress) * 0.42F;
        if (Math.abs(target - zoomProgress) < 0.015F) {
            zoomProgress = target;
        }
    }

    public static boolean isZooming() {
        return zoomProgress > 0.015F;
    }

    public static double getFovMultiplier() {
        return 1.0D - 0.58D * zoomProgress;
    }

    public static void reset() {
        rightMouseDown = false;
        zooming = false;
        zoomProgress = 0.0F;
    }
}
