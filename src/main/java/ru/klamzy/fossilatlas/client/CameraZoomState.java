package ru.klamzy.fossilatlas.client;

/** Input and render state for the camera's hold-to-zoom action. */
public final class CameraZoomState {
    private static volatile boolean rightMouseDown;
    private static volatile boolean zooming;

    private CameraZoomState() {}

    public static boolean isRightMouseDown() {
        return rightMouseDown;
    }

    public static void setRightMouseDown(boolean value) {
        rightMouseDown = value;
    }

    public static boolean isZooming() {
        return zooming;
    }

    public static void setZooming(boolean value) {
        zooming = value;
    }

    public static void reset() {
        rightMouseDown = false;
        zooming = false;
    }
}
