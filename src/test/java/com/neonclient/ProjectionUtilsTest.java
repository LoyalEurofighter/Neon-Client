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
    void segmentCrossingNearPlaneIsClippedNotDropped() {
        Matrix4f view = new Matrix4f().identity();
        Matrix4f proj = new Matrix4f().perspective((float) Math.toRadians(70.0), 16.0f / 9.0f, 0.05f, 1000.0f);
        ProjectionUtils.update(0.0, 64.0, 0.0, view, proj);

        // Camera inside a block: one end 0.5 behind the camera, the other 0.5 in front
        assertNotNull(ProjectionUtils.projectSegment(0.0, 64.0, 0.5, 0.0, 64.0, -0.5, 1920, 1080));
        // Fully behind the camera is still dropped
        assertNull(ProjectionUtils.projectSegment(0.0, 64.0, 1.0, 0.0, 64.0, 2.0, 1920, 1080));
        // Points that are off-screen but in front are still projected (no NDC culling)
        assertNotNull(ProjectionUtils.projectToScreen(-5.0, 64.0, -1.0, 1920, 1080));

        ProjectionUtils.reset();
    }
}
