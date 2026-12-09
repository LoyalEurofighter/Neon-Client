package com.neonclient.util;

import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Pure-JOML 3D world-space to 2D scaled-screen-space projection utility.
 * Matrices are updated once per frame from {@link com.neonclient.mixin.client.WorldRendererMixin}
 * so projected overlays remain Sodium/Iris-safe and accurate across FOV and GUI scale changes.
 */
public final class ProjectionUtils {
    private static final Matrix4f MODEL_VIEW_PROJECTION = new Matrix4f();
    private static double camX;
    private static double camY;
    private static double camZ;
    private static boolean valid;

    private ProjectionUtils() {
    }

    public record ScreenPoint(float x, float y, float depth) {
    }

    public static void update(double cameraX, double cameraY, double cameraZ, Matrix4f positionMatrix, Matrix4f projectionMatrix) {
        camX = cameraX;
        camY = cameraY;
        camZ = cameraZ;
        MODEL_VIEW_PROJECTION.set(projectionMatrix).mul(positionMatrix);
        valid = true;
    }

    public static void reset() {
        valid = false;
    }

    /**
     * Projects a 3D world coordinate to 2D scaled GUI coordinates, or returns {@code null}
     * if the point is behind the camera or matrices have not been captured yet.
     */
    public static ScreenPoint projectToScreen(double worldX, double worldY, double worldZ, int scaledWidth, int scaledHeight) {
        if (!valid || scaledWidth <= 0 || scaledHeight <= 0) {
            return null;
        }
        float relX = (float) (worldX - camX);
        float relY = (float) (worldY - camY);
        float relZ = (float) (worldZ - camZ);

        Vector4f clip = new Vector4f(relX, relY, relZ, 1.0f);
        MODEL_VIEW_PROJECTION.transform(clip);

        if (clip.w <= 0.05f) {
            return null;
        }

        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;
        float ndcZ = clip.z / clip.w;

        // Cull points far outside frustum
        if (ndcZ < -1.0f || ndcZ > 1.0f || ndcX < -1.5f || ndcX > 1.5f || ndcY < -1.5f || ndcY > 1.5f) {
            return null;
        }

        float screenX = (ndcX * 0.5f + 0.5f) * scaledWidth;
        float screenY = (0.5f - ndcY * 0.5f) * scaledHeight;
        return new ScreenPoint(screenX, screenY, clip.w);
    }
}
