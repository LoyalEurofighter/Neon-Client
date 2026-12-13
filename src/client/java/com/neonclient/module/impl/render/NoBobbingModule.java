package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;

/** Feature #32: Disables camera view-bobbing while walking without forcing the vanilla option off. */
public class NoBobbingModule extends Module {
    public final BooleanSetting disableCameraBob = addSetting(
            new BooleanSetting("DisableCameraBob", "Suppress camera screen bobbing while walking", true)
    );

    public NoBobbingModule() {
        super("NoBobbing", "Disables camera view-bobbing while walking for cleaner PvP tracking", Category.RENDER);
    }

    public boolean shouldCancelBob() {
        return isEnabled() && disableCameraBob.get();
    }
}
