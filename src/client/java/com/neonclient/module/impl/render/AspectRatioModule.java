package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;

/** Feature #33: Custom camera projection aspect ratio for stretched PvP or cinematic recordings. */
public class AspectRatioModule extends Module {
    public final NumberSetting ratio = addSetting(
            new NumberSetting("Ratio", "Target projection aspect ratio (e.g. 1.33 = 4:3, 1.78 = 16:9)", 1.33, 0.75, 3.0, 0.01)
    );

    public AspectRatioModule() {
        super("AspectRatio", "Overrides camera projection aspect ratio for stretched PvP or recordings", Category.RENDER);
    }

    public static float clampRatio(double ratio) {
        return (float) Math.max(0.5, Math.min(4.0, ratio));
    }

    public float getEffectiveRatio(float vanillaAspect) {
        return isEnabled() ? clampRatio(ratio.get()) : vanillaAspect;
    }
}
