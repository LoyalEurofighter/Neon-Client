package com.neonclient.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RenderEnvironmentStateTest {
    @AfterEach
    void tearDown() {
        RenderEnvironmentState.reset();
        while (RenderEnvironmentState.isInRenderScope()) {
            RenderEnvironmentState.exitRenderScope();
        }
    }

    @Test
    void overridesOnlyApplyInsideRenderScope() {
        RenderEnvironmentState.setTimeOverride(true, 18000L);
        RenderEnvironmentState.setWeatherOverride(RenderEnvironmentState.WeatherOverride.CLEAR);

        // Outside render scope (e.g., WeatherNotifier tick) -> real world values preserved
        assertFalse(RenderEnvironmentState.isTimeOverrideActive());
        assertFalse(RenderEnvironmentState.isWeatherOverrideActive());
        assertEquals(0.85f, RenderEnvironmentState.resolveRainGradient(0.85f), 1e-6f);
        assertEquals(0.6f, RenderEnvironmentState.resolveThunderGradient(0.6f), 1e-6f);

        // Inside nested render scope -> overrides active
        RenderEnvironmentState.enterRenderScope();
        RenderEnvironmentState.enterRenderScope();
        assertTrue(RenderEnvironmentState.isTimeOverrideActive());
        assertEquals(18000L, RenderEnvironmentState.getOverrideTimeOfDay());
        assertEquals(0.0f, RenderEnvironmentState.resolveRainGradient(0.85f), 1e-6f);
        assertEquals(0.0f, RenderEnvironmentState.resolveThunderGradient(0.6f), 1e-6f);

        // Exiting one level stays in scope; exiting second level leaves scope
        RenderEnvironmentState.exitRenderScope();
        assertTrue(RenderEnvironmentState.isInRenderScope());
        RenderEnvironmentState.exitRenderScope();
        assertFalse(RenderEnvironmentState.isInRenderScope());
        assertEquals(0.85f, RenderEnvironmentState.resolveRainGradient(0.85f), 1e-6f);
    }

    @Test
    void resetClearsAllOverrides() {
        RenderEnvironmentState.setTimeOverride(true, 12000L);
        RenderEnvironmentState.setWeatherOverride(RenderEnvironmentState.WeatherOverride.THUNDER);
        RenderEnvironmentState.reset();

        RenderEnvironmentState.enterRenderScope();
        assertFalse(RenderEnvironmentState.isTimeOverrideActive());
        assertFalse(RenderEnvironmentState.isWeatherOverrideActive());
        assertFalse(RenderEnvironmentState.shouldSuppressPrecipitation());
        assertEquals(0.25f, RenderEnvironmentState.resolveRainGradient(0.25f), 1e-6f);
    }
}
