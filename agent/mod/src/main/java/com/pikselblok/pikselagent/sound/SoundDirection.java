package com.pikselblok.pikselagent.sound;

/** Where a sound is relative to where the player faces, in Minecraft's yaw convention (0 = +Z, 90 = -X). */
final class SoundDirection {
    private static final String[] SECTOR_LABELS = {
        "front", "front-right", "right", "behind-right", "behind", "behind-left", "left", "front-left"
    };

    private SoundDirection() {}

    /**
     * Angle from the facing direction to the sound, in (-180, 180]; positive is to the player's right, because yaw
     * grows when the player turns right.
     */
    static double relativeYawDegrees(float playerYaw, double deltaX, double deltaZ) {
        double soundYaw = Math.toDegrees(Math.atan2(-deltaX, deltaZ));
        return wrapDegrees(soundYaw - playerYaw);
    }

    /** One of eight 45-degree sectors centred on front, right, behind and left. */
    static String label(double relativeYawDegrees) {
        double normalized = wrapDegrees(relativeYawDegrees);
        double clockwise = normalized < 0 ? normalized + 360 : normalized;
        int sector = (int) Math.floor((clockwise + 22.5) / 45.0) % SECTOR_LABELS.length;
        return SECTOR_LABELS[sector];
    }

    static double wrapDegrees(double degrees) {
        double wrapped = degrees % 360.0;
        if (wrapped <= -180.0) {
            wrapped += 360.0;
        } else if (wrapped > 180.0) {
            wrapped -= 360.0;
        }
        return wrapped;
    }
}
