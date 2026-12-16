package com.pikselblok.pikselagent.camera;

/**
 * Build lab camera clients (started with -Dpikselblok.camera=true) run without a visible window, never take the mouse
 * and never open an audio device: they run on the owner's desktop next to whatever else is open there.
 */
public final class CameraMode {
    public static final boolean ENABLED = Boolean.getBoolean("pikselblok.camera");

    private CameraMode() {}
}
