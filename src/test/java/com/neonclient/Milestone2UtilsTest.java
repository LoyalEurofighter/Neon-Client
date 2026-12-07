package com.neonclient;

import com.neonclient.setting.KeybindSetting;
import com.neonclient.util.KeyNameUtils;
import com.neonclient.util.TpsTracker;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.*;

class Milestone2UtilsTest {
    @Test
    void tpsTrackerEstimatesAndClampsTps() {
        TpsTracker tracker = new TpsTracker(null);
        assertEquals(20.0f, tracker.getTps(), 1e-3f);

        long t0 = 1_000_000_000L;
        tracker.recordTickUpdate(t0);
        // 2 seconds for 20 ticks -> 10.0 TPS
        tracker.recordTickUpdate(t0 + 2_000_000_000L);
        assertEquals(10.0f, tracker.getTps(), 0.05f);

        // Reset restores default 20.0 TPS
        tracker.reset();
        assertEquals(20.0f, tracker.getTps(), 1e-3f);
    }

    @Test
    void keyNameUtilsFormatsKeyboardAndMouseBinds() {
        assertEquals("NONE", KeyNameUtils.formatBind(KeybindSetting.Keybind.NONE));
        assertEquals("RSHIFT", KeyNameUtils.formatBind(KeybindSetting.Keybind.key(GLFW.GLFW_KEY_RIGHT_SHIFT)));
        assertEquals("C", KeyNameUtils.formatBind(KeybindSetting.Keybind.key(GLFW.GLFW_KEY_C, KeybindSetting.BindMode.HOLD)));
        assertEquals("MB4", KeyNameUtils.formatBind(KeybindSetting.Keybind.mouse(3, KeybindSetting.BindMode.TOGGLE)));
    }
}
