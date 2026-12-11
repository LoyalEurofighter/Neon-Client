package com.neonclient.util;

/**
 * Coordinates strictly render-scoped client-side time-of-day and weather overrides.
 *
 * <p>Overrides are ONLY active while inside a render scope ({@code WorldRenderer.render} or
 * {@code LightmapTextureManager.update}) or inside precipitation-only render hooks
 * ({@code WeatherRendering}). Gameplay ticks such as {@code WeatherNotifierModule} always read
 * the true server world state.
 */
public final class RenderEnvironmentState {
    public enum WeatherOverride {
        NONE,
        CLEAR,
        RAIN,
        THUNDER
    }

    private static final ThreadLocal<Integer> RENDER_DEPTH = ThreadLocal.withInitial(() -> 0);

    private static volatile boolean timeOverrideEnabled;
    private static volatile long overrideTimeOfDay = 6000L;
    private static volatile WeatherOverride weatherOverride = WeatherOverride.NONE;

    private RenderEnvironmentState() {
    }

    public static void enterRenderScope() {
        RENDER_DEPTH.set(RENDER_DEPTH.get() + 1);
    }

    public static void exitRenderScope() {
        int next = RENDER_DEPTH.get() - 1;
        RENDER_DEPTH.set(Math.max(0, next));
    }

    public static boolean isInRenderScope() {
        return RENDER_DEPTH.get() > 0;
    }

    public static void setTimeOverride(boolean enabled, long timeOfDay) {
        timeOverrideEnabled = enabled;
        overrideTimeOfDay = Math.floorMod(timeOfDay, 24000L);
    }

    public static void clearTimeOverride() {
        timeOverrideEnabled = false;
    }

    public static boolean isTimeOverrideActive() {
        return timeOverrideEnabled && isInRenderScope();
    }

    public static long getOverrideTimeOfDay() {
        return overrideTimeOfDay;
    }

    public static void setWeatherOverride(WeatherOverride override) {
        weatherOverride = override == null ? WeatherOverride.NONE : override;
    }

    public static WeatherOverride getWeatherOverride() {
        return weatherOverride;
    }

    public static boolean isWeatherOverrideActive() {
        return weatherOverride != WeatherOverride.NONE && isInRenderScope();
    }

    public static boolean shouldSuppressPrecipitation() {
        return weatherOverride == WeatherOverride.CLEAR;
    }

    public static float resolveRainGradient(float original) {
        if (!isWeatherOverrideActive()) {
            return original;
        }
        return switch (weatherOverride) {
            case CLEAR -> 0.0f;
            case RAIN, THUNDER -> 1.0f;
            case NONE -> original;
        };
    }

    public static float resolveThunderGradient(float original) {
        if (!isWeatherOverrideActive()) {
            return original;
        }
        return switch (weatherOverride) {
            case CLEAR, RAIN -> 0.0f;
            case THUNDER -> 1.0f;
            case NONE -> original;
        };
    }

    /** Resets all overrides (e.g. on Panic or module disable). */
    public static void reset() {
        timeOverrideEnabled = false;
        weatherOverride = WeatherOverride.NONE;
    }
}
