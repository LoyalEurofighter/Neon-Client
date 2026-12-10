package com.neonclient.util;

/** Minimal HSV <-> RGB helpers (no java.awt) for the ClickGUI color picker. */
public final class HsvUtil {
    private HsvUtil() {
    }

    /** h, s, v all in 0..1. Returns 0xRRGGBB (no alpha). */
    public static int toRgb(float h, float s, float v) {
        h = h - (float) Math.floor(h);
        s = Math.max(0f, Math.min(1f, s));
        v = Math.max(0f, Math.min(1f, v));
        float hh = h * 6f;
        int i = (int) Math.floor(hh) % 6;
        float f = hh - (float) Math.floor(hh);
        float p = v * (1 - s);
        float q = v * (1 - s * f);
        float t = v * (1 - s * (1 - f));
        float r, g, b;
        switch (i) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
    }

    /** Returns {h, s, v} in 0..1 for the RGB part of the given color. */
    public static float[] fromRgb(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float h;
        if (d == 0) {
            h = 0;
        } else if (max == r) {
            h = (((g - b) / d) % 6f) / 6f;
        } else if (max == g) {
            h = (((b - r) / d) + 2f) / 6f;
        } else {
            h = (((r - g) / d) + 4f) / 6f;
        }
        if (h < 0) {
            h += 1f;
        }
        return new float[]{h, max == 0 ? 0 : d / max, max};
    }
}
