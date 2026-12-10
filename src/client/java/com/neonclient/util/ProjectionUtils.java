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

    /**
     * Projects a world-space convex polygon, clipping it against the near plane so that
     * partially-behind-camera polygons still fill correctly. Returns flat screen {x,y,...}
     * coordinates (may lie outside the screen), or {@code null} if nothing is visible.
     * {@code worldXyz} is {x0,y0,z0,x1,y1,z1,...}.
     */
    public static float[] projectPolygon(double[] worldXyz, int scaledWidth, int scaledHeight) {
        if (!valid || scaledWidth <= 0 || scaledHeight <= 0) {
            return null;
        }
        int n = worldXyz.length / 3;
        float[][] in = new float[n][];
        for (int i = 0; i < n; i++) {
            Vector4f c = new Vector4f(
                    (float) (worldXyz[i * 3] - camX),
                    (float) (worldXyz[i * 3 + 1] - camY),
                    (float) (worldXyz[i * 3 + 2] - camZ), 1.0f);
            MODEL_VIEW_PROJECTION.transform(c);
            in[i] = new float[]{c.x, c.y, c.w};
        }
        float[][] clipped = clipNear(in, 0.05f);
        if (clipped.length < 3) {
            return null;
        }
        float[] out = new float[clipped.length * 2];
        for (int i = 0; i < clipped.length; i++) {
            float[] c = clipped[i];
            out[i * 2] = (c[0] / c[2] * 0.5f + 0.5f) * scaledWidth;
            out[i * 2 + 1] = (0.5f - c[1] / c[2] * 0.5f) * scaledHeight;
        }
        return out;
    }

    /** Sutherland-Hodgman clip of {x,y,w} clip-space points against w >= nearW. */
    static float[][] clipNear(float[][] in, float nearW) {
        java.util.List<float[]> out = new java.util.ArrayList<>();
        int n = in.length;
        for (int i = 0; i < n; i++) {
            float[] a = in[i];
            float[] b = in[(i + 1) % n];
            boolean aIn = a[2] >= nearW;
            boolean bIn = b[2] >= nearW;
            if (aIn) {
                out.add(a);
            }
            if (aIn != bIn) {
                float t = (nearW - a[2]) / (b[2] - a[2]);
                out.add(new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, nearW});
            }
        }
        return out.toArray(new float[0][]);
    }
}
