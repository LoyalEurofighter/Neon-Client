package com.neonclient.util;

/** Scanline rasterizer for convex polygons given as flat {x0,y0,x1,y1,...} screen coordinates. */
public final class PolygonRasterizer {
    private PolygonRasterizer() {
    }

    @FunctionalInterface
    public interface SpanSink {
        /** Fill the horizontal span [x0, x1) on row y. */
        void span(int x0, int y, int x1);
    }

    public static void rasterize(float[] pts, int clipW, int clipH, SpanSink sink) {
        int n = pts.length / 2;
        if (n < 3 || clipW <= 0 || clipH <= 0) {
            return;
        }
        float minY = Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            float y = pts[i * 2 + 1];
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
        }
        int yStart = (int) Math.max(0, Math.floor(minY));
        int yEnd = (int) Math.min(clipH - 1, Math.ceil(maxY));
        for (int y = yStart; y <= yEnd; y++) {
            float yc = y + 0.5f;
            float lo = Float.MAX_VALUE;
            float hi = -Float.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float x0 = pts[i * 2], y0 = pts[i * 2 + 1];
                float x1 = pts[j * 2], y1 = pts[j * 2 + 1];
                if ((y0 <= yc && yc < y1) || (y1 <= yc && yc < y0)) {
                    float x = x0 + (yc - y0) / (y1 - y0) * (x1 - x0);
                    lo = Math.min(lo, x);
                    hi = Math.max(hi, x);
                }
            }
            if (lo > hi) {
                continue;
            }
            int xa = (int) Math.max(0, Math.min(clipW, Math.round(lo)));
            int xb = (int) Math.max(0, Math.min(clipW, Math.round(hi)));
            if (xb > xa) {
                sink.span(xa, y, xb);
            }
        }
    }
}
