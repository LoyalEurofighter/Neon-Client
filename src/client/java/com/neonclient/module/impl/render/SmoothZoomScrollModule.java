package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;

/** Feature #35: Scroll the mouse wheel while zooming ({@link ZoomModule}) to adjust magnification smoothly. */
public class SmoothZoomScrollModule extends Module {
    public final NumberSetting stepFov = addSetting(new NumberSetting("StepFOV", "FOV degrees adjusted per scroll notch", 4.0, 1.0, 12.0, 0.5));
    public final NumberSetting minFov = addSetting(new NumberSetting("MinFOV", "Tightest allowed zoom FOV", 5.0, 2.0, 25.0, 1.0));
    public final NumberSetting maxFov = addSetting(new NumberSetting("MaxFOV", "Widest allowed zoom FOV", 60.0, 25.0, 80.0, 1.0));
    public final BooleanSetting resetOnRelease = addSetting(new BooleanSetting("ResetOnRelease", "Reset scroll offset when Zoom is released", true));

    private double scrollOffset = 0.0;

    public SmoothZoomScrollModule() {
        super("SmoothZoomScroll", "Scroll mouse wheel while zooming to smoothly adjust magnification", Category.RENDER);
        setDrawn(false);
    }

    @Override
    protected void onDisable() {
        scrollOffset = 0.0;
    }

    public static float computeAdjustedFov(float baseFov, double scrollOffset, double minFov, double maxFov) {
        double lo = Math.min(minFov, maxFov);
        double hi = Math.max(minFov, maxFov);
        return (float) Math.max(lo, Math.min(hi, baseFov + scrollOffset));
    }

    public void onScroll(double verticalDelta, float baseFov) {
        // Scroll up (+1) zooms in (lower FOV), scroll down (-1) zooms out (higher FOV)
        double next = scrollOffset - verticalDelta * stepFov.get();
        double minOff = minFov.get() - baseFov;
        double maxOff = maxFov.get() - baseFov;
        scrollOffset = Math.max(minOff, Math.min(maxOff, next));
    }

    public float applyToZoomFov(float baseFov) {
        return computeAdjustedFov(baseFov, scrollOffset, minFov.get(), maxFov.get());
    }

    public void onZoomReleased() {
        if (resetOnRelease.get()) {
            scrollOffset = 0.0;
        }
    }
}
