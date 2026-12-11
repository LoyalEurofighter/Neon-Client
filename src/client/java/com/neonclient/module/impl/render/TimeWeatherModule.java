package com.neonclient.module.impl.render;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.EnumSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderEnvironmentState;

/**
 * Client-only render-scoped time-of-day and weather changer.
 * Strictly hooked at render time via {@link RenderEnvironmentState} so gameplay modules such as
 * {@link com.neonclient.module.impl.misc.WeatherNotifierModule} continue reading real world state.
 */
public class TimeWeatherModule extends Module {
    public enum TimePreset {
        CUSTOM,
        DAWN,
        NOON,
        SUNSET,
        MIDNIGHT
    }

    public enum WeatherMode {
        UNCHANGED,
        CLEAR,
        RAIN,
        THUNDER
    }

    private final BooleanSetting overrideTime = addSetting(
            new BooleanSetting("OverrideTime", "Lock client-side rendered time of day", true)
    );
    private final EnumSetting<TimePreset> timePreset = addSetting(
            new EnumSetting<>("TimePreset", "Quick time-of-day preset or Custom slider", TimePreset.SUNSET)
    );
    private final NumberSetting customTime = addSetting(
            new NumberSetting("CustomTime", "Custom time of day in ticks (0-24000)", 12500.0, 0.0, 24000.0, 100.0)
    );
    private final EnumSetting<WeatherMode> weather = addSetting(
            new EnumSetting<>("Weather", "Client-side rendered weather override", WeatherMode.CLEAR)
    );

    public TimeWeatherModule() {
        super("TimeWeather", "Client-side render-only time of day and weather changer", Category.RENDER);
        timePreset.visibleWhen(overrideTime::get);
        customTime.visibleWhen(() -> overrideTime.get() && timePreset.get() == TimePreset.CUSTOM);
    }

    @Override
    protected void onEnable() {
        applyState();
    }

    @Override
    protected void onDisable() {
        RenderEnvironmentState.reset();
    }

    @Override
    protected void onDisconnect() {
        RenderEnvironmentState.reset();
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        applyState();
    }

    private void applyState() {
        if (overrideTime.get()) {
            long ticks = switch (timePreset.get()) {
                case DAWN -> 23000L;
                case NOON -> 6000L;
                case SUNSET -> 12500L;
                case MIDNIGHT -> 18000L;
                case CUSTOM -> customTime.getInt();
            };
            RenderEnvironmentState.setTimeOverride(true, ticks);
        } else {
            RenderEnvironmentState.clearTimeOverride();
        }

        RenderEnvironmentState.WeatherOverride override = switch (weather.get()) {
            case CLEAR -> RenderEnvironmentState.WeatherOverride.CLEAR;
            case RAIN -> RenderEnvironmentState.WeatherOverride.RAIN;
            case THUNDER -> RenderEnvironmentState.WeatherOverride.THUNDER;
            case UNCHANGED -> RenderEnvironmentState.WeatherOverride.NONE;
        };
        RenderEnvironmentState.setWeatherOverride(override);
    }
}
