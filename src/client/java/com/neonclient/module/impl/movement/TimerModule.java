package com.neonclient.module.impl.movement;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;

/**
 * Tier 3 Movement module: adjusts client tick speed via {@link com.neonclient.mixin.client.RenderTickCounterMixin}.
 * Useful for benchmarking server-side timer/tick-rate anticheat checks.
 */
public class TimerModule extends Module {
    private final NumberSetting multiplier = addSetting(
            new NumberSetting("Multiplier", "Tick speed multiplier (1.0 = vanilla)", 1.2, 0.1, 5.0, 0.05)
    );

    public TimerModule() {
        super("Timer", "Scales client tick rate via RenderTickCounter.Dynamic", Category.MOVEMENT);
        setAutoDisableOnDisconnect(true);
    }

    public float getMultiplier() {
        return isEnabled() ? multiplier.getFloat() : 1.0f;
    }

    @Override
    public String getHudSuffix() {
        return String.format("%.2fx", multiplier.get());
    }
}
