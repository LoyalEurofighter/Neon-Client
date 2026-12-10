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
    /** Clip-space w below this is treated as 'at/behind the camera' (near plane). */
    private static final float NEAR_W = 0.05f;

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

        if (clip.w <= NEAR_W) {
            return null;
        }

        // NOTE: no frustum/NDC culling here on purpose. Points that are off-screen (or beyond the far
        // plane) still project fine; dropping them made nearby boxes lose edges and vanish.
        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;

        float screenX = (ndcX * 0.5f + 0.5f) * scaledWidth;
        float screenY = (0.5f - ndcY * 0.5f) * scaledHeight;
        return new ScreenPoint(screenX, screenY, clip.w);
    }

    /**
     * Projects a world-space line segment to scaled GUI coordinates, clipping it against the near
     * plane first. Unlike projecting both endpoints separately, a segment with one end behind the
     * camera (e.g. the edges of a block you are standing in or next to) is still drawn from its
     * visible part. Returns {@code {x0, y0, x1, y1}} or {@code null} if fully behind the camera.
     */
    public static float[] projectSegment(
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            int scaledWidth, int scaledHeight
    ) {
        if (!valid || scaledWidth <= 0 || scaledHeight <= 0) {
            return null;
        }
        Vector4f a = new Vector4f((float) (x0 - camX), (float) (y0 - camY), (float) (z0 - camZ), 1.0f);
        Vector4f b = new Vector4f((float) (x1 - camX), (float) (y1 - camY), (float) (z1 - camZ), 1.0f);
        MODEL_VIEW_PROJECTION.transform(a);
        MODEL_VIEW_PROJECTION.transform(b);

        boolean aIn = a.w > NEAR_W;
        boolean bIn = b.w > NEAR_W;
        if (!aIn && !bIn) {
            return null;
        }
        if (!aIn || !bIn) {
            // Move the behind-camera endpoint onto the near plane (w == NEAR_W)
            float t = (NEAR_W - a.w) / (b.w - a.w);
            Vector4f hit = new Vector4f(
                    a.x + (b.x - a.x) * t,
                    a.y + (b.y - a.y) * t,
                    a.z + (b.z - a.z) * t,
                    NEAR_W
            );
            if (!aIn) {
                a = hit;
            } else {
                b = hit;
            }
        }
        return new float[]{
                (a.x / a.w * 0.5f + 0.5f) * scaledWidth,
                (0.5f - a.y / a.w * 0.5f) * scaledHeight,
                (b.x / b.w * 0.5f + 0.5f) * scaledWidth,
                (0.5f - b.y / b.w * 0.5f) * scaledHeight
        };
    }
}
