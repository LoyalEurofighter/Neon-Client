package com.neonclient.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CpsComboTrackerTest {
    @Test
    void tracksRollingCpsComboAndSprintReset() {
        CpsComboTracker tracker = new CpsComboTracker();
        tracker.recordLeftClick(1000);
        tracker.recordLeftClick(1200);
        tracker.recordLeftClick(1500);
        tracker.recordRightClick(1400);

        assertEquals(3, tracker.getLeftCps(1600));
        assertEquals(1, tracker.getRightCps(1600));
        // After 1000ms window expires for the first click
        assertEquals(2, tracker.getLeftCps(2050));

        tracker.recordHit(42, 2000);
        tracker.recordHit(42, 2500);
        assertEquals(2, tracker.getCombo(2600));
        tracker.recordSelfDamaged();
        assertEquals(0, tracker.getCombo(2700));

        tracker.recordSprintReset(3000);
        assertTrue(tracker.isSprintResetActive(3200));
        assertFalse(tracker.isSprintResetActive(3500));
    }
}
