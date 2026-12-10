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

    /**
     * Projects a world-space line segment with proper near-plane clipping, so lines that run
     * behind or through the camera (you are next to / inside a marked block) stay visible.
     * Returns screen {x0, y0, x1, y1} clipped to the screen rectangle plus a margin, or null.
     */
    public static float[] projectSegment(double ax, double ay, double az, double bx, double by, double bz,
                                         int scaledWidth, int scaledHeight) {
        if (!valid || scaledWidth <= 0 || scaledHeight <= 0) {
            return null;
        }
        Vector4f a = new Vector4f((float) (ax - camX), (float) (ay - camY), (float) (az - camZ), 1.0f);
        Vector4f b = new Vector4f((float) (bx - camX), (float) (by - camY), (float) (bz - camZ), 1.0f);
        MODEL_VIEW_PROJECTION.transform(a);
        MODEL_VIEW_PROJECTION.transform(b);
        float[][] clipped = clipNear(new float[][]{{a.x, a.y, a.w}, {b.x, b.y, b.w}}, 0.05f, true);
        if (clipped.length < 2) {
            return null;
        }
        float[] seg = new float[]{
                (clipped[0][0] / clipped[0][2] * 0.5f + 0.5f) * scaledWidth,
                (0.5f - clipped[0][1] / clipped[0][2] * 0.5f) * scaledHeight,
                (clipped[1][0] / clipped[1][2] * 0.5f + 0.5f) * scaledWidth,
                (0.5f - clipped[1][1] / clipped[1][2] * 0.5f) * scaledHeight};
        return clipSegmentToRect(seg, -40f, -40f, scaledWidth + 40f, scaledHeight + 40f);
    }

    /** Near-plane clip of a 2-point segment (not a polygon): keeps the part with w >= nearW. */
    static float[][] clipNear(float[][] in, float nearW, boolean segment) {
        if (!segment) {
            return clipNear(in, nearW);
        }
        float[] a = in[0];
        float[] b = in[1];
        boolean aIn = a[2] >= nearW;
        boolean bIn = b[2] >= nearW;
        if (!aIn && !bIn) {
            return new float[0][];
        }
        if (aIn && bIn) {
            return in;
        }
        float t = (nearW - a[2]) / (b[2] - a[2]);
        float[] hit = new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, nearW};
        return aIn ? new float[][]{a, hit} : new float[][]{hit, b};
    }

    /** Liang-Barsky clip of {x0,y0,x1,y1} to a rectangle; returns null if fully outside. */
    public static float[] clipSegmentToRect(float[] seg, float minX, float minY, float maxX, float maxY) {
        float x0 = seg[0], y0 = seg[1], dx = seg[2] - seg[0], dy = seg[3] - seg[1];
        float t0 = 0f, t1 = 1f;
        float[] p = {-dx, dx, -dy, dy};
        float[] q = {x0 - minX, maxX - x0, y0 - minY, maxY - y0};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0f) {
                if (q[i] < 0f) {
                    return null;
                }
            } else {
                float r = q[i] / p[i];
                if (p[i] < 0f) {
                    if (r > t1) return null;
                    if (r > t0) t0 = r;
                } else {
                    if (r < t0) return null;
                    if (r < t1) t1 = r;
                }
            }
        }
        return new float[]{x0 + t0 * dx, y0 + t0 * dy, x0 + t1 * dx, y0 + t1 * dy};
    }

    /**
     * Like {@link #projectToScreen} but never returns null once matrices are known: points that are
     * off-screen or behind the camera are pinned to the screen edge (pointing toward the target),
     * so a marker stays visible at any distance, including when you stand inside it.
     */
    public static ScreenPoint projectClamped(double worldX, double worldY, double worldZ,
                                             int scaledWidth, int scaledHeight, int marginX, int marginTop, int marginBottom) {
        if (!valid || scaledWidth <= 0 || scaledHeight <= 0) {
            return null;
        }
        Vector4f clip = new Vector4f((float) (worldX - camX), (float) (worldY - camY), (float) (worldZ - camZ), 1.0f);
        MODEL_VIEW_PROJECTION.transform(clip);
        float dx;
        float dy;
        boolean behind = clip.w <= 0.05f;
        if (behind) {
            dx = -clip.x;
            dy = -clip.y;
        } else {
            dx = clip.x / clip.w;
            dy = clip.y / clip.w;
        }
        float halfW = scaledWidth * 0.5f;
        float halfH = scaledHeight * 0.5f;
        float limX = Math.max(0.01f, (halfW - marginX) / halfW);
        float limTop = Math.max(0.01f, (halfH - marginTop) / halfH);
        float limBottom = Math.max(0.01f, (halfH - marginBottom) / halfH);
        float k = 1.0f;
        if (behind && dx == 0f && dy == 0f) {
            dy = -limBottom; // straight behind: park at bottom center
        }
        float lx = dx >= 0 ? limX : limX;
        float ly = dy >= 0 ? limTop : limBottom;
        if (Math.abs(dx) > lx) {
            k = Math.min(k, lx / Math.abs(dx));
        }
        if (Math.abs(dy) > ly) {
            k = Math.min(k, ly / Math.abs(dy));
        }
        if (behind) {
            // behind the camera: always pin to the edge in the (flipped) direction
            float m = Math.max(Math.abs(dx) / lx, Math.abs(dy) / ly);
            k = m > 0f ? 1.0f / m : 1.0f;
        }
        float ndcX = dx * k;
        float ndcY = dy * k;
        return new ScreenPoint((ndcX * 0.5f + 0.5f) * scaledWidth, (0.5f - ndcY * 0.5f) * scaledHeight, Math.max(0.05f, clip.w));
    }
}
