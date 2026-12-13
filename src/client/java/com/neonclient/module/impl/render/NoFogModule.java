package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;

/** Feature #30: Client-side toggle to remove world, Nether, lava, water, and blindness fog. */
public class NoFogModule extends Module {
    public final BooleanSetting worldFog = addSetting(new BooleanSetting("WorldFog", "Remove terrain, Nether, lava, water, and blindness fog", true));

    public NoFogModule() {
        super("NoFog", "Removes terrain, Nether, lava, water, and blindness fog", Category.RENDER);
    }

    public boolean shouldDisableFog() {
        return isEnabled() && worldFog.get();
    }
}
