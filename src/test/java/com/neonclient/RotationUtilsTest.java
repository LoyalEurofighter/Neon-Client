package com.neonclient;

import com.neonclient.util.RotationUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RotationUtilsTest {
    @Test
    void computesCardinalYawAndPitch() {
        // Looking South (+Z) -> yaw = 0, pitch = 0
        RotationUtils.Rotation south = RotationUtils.getRotationTo(0, 0, 0, 0, 0, 10);
        assertEquals(0.0f, south.yaw(), 1e-3f);
        assertEquals(0.0f, south.pitch(), 1e-3f);

        // Looking West (-X) -> yaw = 90
        RotationUtils.Rotation west = RotationUtils.getRotationTo(0, 0, 0, -10, 0, 0);
        assertEquals(90.0f, west.yaw(), 1e-3f);

        // Looking East (+X) -> yaw = -90
        RotationUtils.Rotation east = RotationUtils.getRotationTo(0, 0, 0, 10, 0, 0);
        assertEquals(-90.0f, east.yaw(), 1e-3f);

        // Looking straight up (+Y) -> pitch = -90
        RotationUtils.Rotation up = RotationUtils.getRotationTo(0, 0, 0, 0, 10, 0);
        assertEquals(-90.0f, up.pitch(), 1e-3f);

        // Looking straight down (-Y) -> pitch = +90
        RotationUtils.Rotation down = RotationUtils.getRotationTo(0, 0, 0, 0, -10, 0);
        assertEquals(90.0f, down.pitch(), 1e-3f);
    }

    @Test
    void wrapsAndSmoothsAnglesAcrossBoundary() {
        assertEquals(-170.0f, RotationUtils.wrapDegrees(190.0f), 1e-3f);
        assertEquals(20.0f, RotationUtils.angleDifference(170.0f, -170.0f), 1e-3f);
        assertEquals(175.0f, RotationUtils.smoothAngle(170.0f, -170.0f, 5.0f), 1e-3f);
        assertEquals(-170.0f, RotationUtils.smoothAngle(170.0f, -170.0f, 30.0f), 1e-3f);
    }
}
