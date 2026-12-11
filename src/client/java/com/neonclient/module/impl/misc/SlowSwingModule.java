package com.neonclient.module.impl.misc;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;

/**
 * Client-side visual swing animation slowdown (purely cosmetic, does not alter attack speed).
 */
public class SlowSwingModule extends Module {
    private final NumberSetting speed = addSetting(
            new NumberSetting("Duration", "Hand swing animation duration in ticks", 14.0, 6.0, 30.0, 1.0)
    );

    public SlowSwingModule() {
        super("SlowSwing", "Slows down the visual hand swing animation", Category.WIND);
    }

    public int modifiedSwingDuration(int original) {
        return Math.max(original, speed.getInt());
    }
}
