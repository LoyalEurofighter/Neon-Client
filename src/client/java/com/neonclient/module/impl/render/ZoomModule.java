package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.KeybindSetting;
import com.neonclient.setting.NumberSetting;
import org.lwjgl.glfw.GLFW;

/**
 * Tier 1 Render module: smoothly interpolates FOV when held/enabled and optionally
 * scales mouse sensitivity for steady aiming while zoomed in.
 */
public class ZoomModule extends Module {
    private final NumberSetting targetFov = addSetting(
            new NumberSetting("TargetFOV", "Target field of view while zoomed in", 25.0, 5.0, 70.0, 1.0)
    );
    private final NumberSetting smoothSpeed = addSetting(
            new NumberSetting("SmoothSpeed", "FOV interpolation speed (higher = snappier)", 14.0, 1.0, 30.0, 1.0)
    );
    private final BooleanSetting scaleSensitivity = addSetting(
            new BooleanSetting("ScaleSensitivity", "Reduce mouse sensitivity proportionally while zoomed", true)
    );

    private float currentFov = -1.0f;
    private long lastFrameNanos = -1L;
    private float lastVanillaFov = 70.0f;

    public ZoomModule() {
        super("Zoom", "Smoothly zooms camera FOV and scales mouse sensitivity", Category.RENDER);
        setKeybind(KeybindSetting.Keybind.key(GLFW.GLFW_KEY_C, KeybindSetting.BindMode.HOLD));
        setDrawn(false);
    }

    public float getBaseTargetFov() {
        return targetFov.getFloat();
    }

    @Override
    protected void onDisable() {
        com.neonclient.NeonClient neon = com.neonclient.NeonClient.getInstance();
        if (neon != null) {
            SmoothZoomScrollModule scrollMod = neon.getModuleManager().get(SmoothZoomScrollModule.class);
            if (scrollMod != null) {
                scrollMod.onZoomReleased();
            }
        }
    }

    /**
     * Called from {@link com.neonclient.mixin.client.GameRendererMixin} to compute the smoothed FOV.
     */
    public float modifyFov(float vanillaFov) {
        this.lastVanillaFov = vanillaFov;
        if (!isEnabled() && currentFov < 0.0f) {
            lastFrameNanos = -1L;
            return vanillaFov;
        }

        long now = System.nanoTime();
        float dt = (lastFrameNanos > 0L)
                ? Math.min(0.1f, (now - lastFrameNanos) / 1_000_000_000.0f)
                : 0.016f;
        lastFrameNanos = now;

        float baseTarget = targetFov.getFloat();
        com.neonclient.NeonClient neon = com.neonclient.NeonClient.getInstance();
        if (neon != null) {
            SmoothZoomScrollModule scrollMod = neon.getModuleManager().get(SmoothZoomScrollModule.class);
            if (scrollMod != null && scrollMod.isEnabled()) {
                baseTarget = scrollMod.applyToZoomFov(baseTarget);
            }
        }
        float desired = isEnabled() ? Math.min(vanillaFov, baseTarget) : vanillaFov;
        if (currentFov < 0.0f) {
            currentFov = vanillaFov;
        }

        float alpha = 1.0f - (float) Math.exp(-smoothSpeed.get() * dt);
        currentFov += (desired - currentFov) * alpha;

        if (!isEnabled() && Math.abs(currentFov - vanillaFov) < 0.05f) {
            currentFov = -1.0f;
            lastFrameNanos = -1L;
            return vanillaFov;
        }
        return currentFov;
    }

    public double getSensitivityMultiplier() {
        if (!scaleSensitivity.get() || !isEnabled() || lastVanillaFov <= 1.0f || currentFov <= 0.0f) {
            return 1.0;
        }
        return Math.max(0.1, Math.min(1.0, currentFov / lastVanillaFov));
    }

    @Override
    protected void onDisconnect() {
        currentFov = -1.0f;
        lastFrameNanos = -1L;
    }
}
