package com.neonclient.util;

/**
 * Pure-Java rotation math helpers (yaw/pitch calculation, wrapping, and step smoothing).
 * Keeping these decoupled from Minecraft internals allows full JUnit testing without launching MC.
 */
public final class RotationUtils {
    private RotationUtils() {
    }

    public record Rotation(float yaw, float pitch) {
    }

    /**
     * Computes Minecraft yaw and pitch (in degrees) from an eye position to a target position.
     *
     * <p>In Minecraft's coordinate system:
     * <ul>
     *   <li>+Z is South (yaw = 0)</li>
     *   <li>-X is West (yaw = 90)</li>
     *   <li>-Z is North (yaw = 180 / -180)</li>
     *   <li>+X is East (yaw = -90)</li>
     *   <li>Pitch is clamped to [-90, 90] (down is +90, up is -90)</li>
     * </ul>
     */
    public static Rotation getRotationTo(
            double fromX, double fromY, double fromZ,
            double toX, double toY, double toZ
    ) {
        double dx = toX - fromX;
        double dy = toY - fromY;
        double dz = toZ - fromZ;
        double horizontalDist = Math.hypot(dx, dz);

        float yaw = wrapDegrees((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
        float pitch = clampPitch((float) -Math.toDegrees(Math.atan2(dy, horizontalDist)));
        return new Rotation(yaw, pitch);
    }

    /**
     * Wraps an angle in degrees to the range {@code [-180, 180)}.
     */
    public static float wrapDegrees(float degrees) {
        float wrapped = degrees % 360.0f;
        if (wrapped >= 180.0f) {
            wrapped -= 360.0f;
        }
        if (wrapped < -180.0f) {
            wrapped += 360.0f;
        }
        return wrapped;
    }

    public static float clampPitch(float pitch) {
        return Math.max(-90.0f, Math.min(90.0f, pitch));
    }

    /**
     * Shortest signed angular delta in degrees from {@code current} to {@code target}, in {@code [-180, 180)}.
     */
    public static float angleDifference(float current, float target) {
        return wrapDegrees(target - current);
    }

    /**
     * Advances {@code current} toward {@code target} by at most {@code maxStep} degrees.
     */
    public static float smoothAngle(float current, float target, float maxStep) {
        if (maxStep <= 0.0f) {
            return current;
        }
        float delta = angleDifference(current, target);
        if (Math.abs(delta) <= maxStep) {
            return wrapDegrees(target);
        }
        return wrapDegrees(current + Math.copySign(maxStep, delta));
    }
}
