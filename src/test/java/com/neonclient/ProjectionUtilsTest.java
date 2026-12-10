package com.neonclient;

import com.neonclient.util.ProjectionUtils;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProjectionUtilsTest {
    @Test
    void projectsPointInFrontOfCameraAndCullsBehind() {
        Matrix4f view = new Matrix4f().identity();
        Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(70.0), 16.0f / 9.0f, 0.05f, 1000.0f);

        ProjectionUtils.update(0.0, 64.0, 0.0, view, proj);

        // Straight ahead along -Z projects to screen center
        ProjectionUtils.ScreenPoint center = ProjectionUtils.projectToScreen(0.0, 64.0, -20.0, 1920, 1080);
        assertNotNull(center);
        assertEquals(960.0f, center.x(), 1.0f);
        assertEquals(540.0f, center.y(), 1.0f);

        // Behind camera (+Z) is culled
        ProjectionUtils.ScreenPoint behind = ProjectionUtils.projectToScreen(0.0, 64.0, 20.0, 1920, 1080);
        assertNull(behind);

        ProjectionUtils.reset();
    }

    @Test
    void markersStayVisibleWhenCloseOrBehind() {
        Matrix4f view = new Matrix4f().identity();
        Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(70.0), 16.0f / 9.0f, 0.05f, 1000.0f);
        ProjectionUtils.update(0.0, 64.0, 0.0, view, proj);

        // Point behind the camera and one far above while standing next to it: clamped, never null
        ProjectionUtils.ScreenPoint behind = ProjectionUtils.projectClamped(0.0, 64.0, 20.0, 1920, 1080, 80, 44, 20);
        assertNotNull(behind);
        assertTrue(behind.x() >= 0 && behind.x() <= 1920 && behind.y() >= 0 && behind.y() <= 1080);
        ProjectionUtils.ScreenPoint above = ProjectionUtils.projectClamped(0.5, 200.0, -0.5, 1920, 1080, 80, 44, 20);
        assertNotNull(above);
        assertTrue(above.y() >= 0 && above.y() <= 1080);

        // A segment passing through the camera (standing inside the box) is still drawn
        float[] seg = ProjectionUtils.projectSegment(-5.0, 64.0, -5.0, 5.0, 64.0, 5.0, 1920, 1080);
        assertNotNull(seg);
    }
}
