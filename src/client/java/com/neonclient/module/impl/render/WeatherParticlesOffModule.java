package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;

/** Feature #47: Disables rain/snow splash particles & ambient rain sound while keeping sky/weather state intact. */
public class WeatherParticlesOffModule extends Module {
    public final BooleanSetting disableSplash = addSetting(
            new BooleanSetting("DisableSplash", "Suppress rain splash particles and weather sound", true)
    );

    public WeatherParticlesOffModule() {
        super("WeatherParticlesOff", "Disables rain/snow splash particles while preserving sky weather state", Category.RENDER);
    }

    public boolean shouldSuppressSplash() {
        return isEnabled() && disableSplash.get();
    }
}
