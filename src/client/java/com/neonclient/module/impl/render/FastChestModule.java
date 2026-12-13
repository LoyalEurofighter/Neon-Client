package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;

/** Feature #46: Freezes chest lid animation for static rendering in large storage rooms. */
public class FastChestModule extends Module {
    public final BooleanSetting staticLid = addSetting(
            new BooleanSetting("StaticLid", "Skip chest lid opening animation for storage room FPS", true)
    );

    public FastChestModule() {
        super("FastChest", "Renders chests as static closed models to boost FPS in storage rooms", Category.RENDER);
    }

    public boolean shouldFreezeLid() {
        return isEnabled() && staticLid.get();
    }
}
