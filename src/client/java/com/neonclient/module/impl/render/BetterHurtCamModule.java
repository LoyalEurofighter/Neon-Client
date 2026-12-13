package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;

/** Feature #31: Configurable damage screen-shake intensity (0% = none, 100% = vanilla). */
public class BetterHurtCamModule extends Module {
    public final NumberSetting intensity = addSetting(
            new NumberSetting("Intensity", "Hurt camera tilt strength (%)", 25.0, 0.0, 100.0, 5.0)
    );

    public BetterHurtCamModule() {
        super("BetterHurtCam", "Scales damage screen-shake intensity from 0% to 100%", Category.RENDER);
    }

    public static float scaleHurtDegrees(float originalDegrees, double intensityPercent) {
        double clamped = Math.max(0.0, Math.min(100.0, intensityPercent));
        return (float) (originalDegrees * (clamped / 100.0));
    }

    public float modifyHurtDegrees(float originalDegrees) {
        return scaleHurtDegrees(originalDegrees, intensity.get());
    }

    public boolean shouldCancelCompletely() {
        return isEnabled() && intensity.get() <= 0.01;
    }
}
