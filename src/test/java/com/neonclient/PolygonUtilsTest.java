package com.neonclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.neonclient.util.HsvUtil;
import com.neonclient.util.PolygonRasterizer;
import com.neonclient.util.ProjectionUtils;
import org.junit.jupiter.api.Test;

class PolygonUtilsTest {
    @Test
    void rasterizesRectangle() {
        int[] area = {0};
        PolygonRasterizer.rasterize(new float[]{2, 2, 10, 2, 10, 6, 2, 6}, 100, 100,
                (x0, y, x1) -> area[0] += x1 - x0);
        assertEquals(8 * 4, area[0]);
    }

    @Test
    void clipsToScreen() {
        int[] max = {0};
        PolygonRasterizer.rasterize(new float[]{-50, -50, 500, -50, 500, 500, -50, 500}, 20, 10,
                (x0, y, x1) -> max[0] = Math.max(max[0], x1));
        assertEquals(20, max[0]);
    }

    @Test
    void hsvRoundTrip() {
        int rgb = 0x00E5FF;
        float[] hsv = HsvUtil.fromRgb(rgb);
        int back = HsvUtil.toRgb(hsv[0], hsv[1], hsv[2]);
        assertTrue(Math.abs(((back >> 8) & 0xFF) - 0xE5) <= 1);
        assertEquals(0xFF0000, HsvUtil.toRgb(0f, 1f, 1f));
    }

    @Test
    void segmentClipKeepsInsidePartAndDropsOutside() {
        float[] kept = ProjectionUtils.clipSegmentToRect(new float[]{-100, 5, 100, 5}, 0, 0, 50, 50);
        assertEquals(0f, kept[0], 0.001f);
        assertEquals(50f, kept[2], 0.001f);
        assertEquals(null, ProjectionUtils.clipSegmentToRect(new float[]{-10, -10, -5, -2}, 0, 0, 50, 50));
    }
}
