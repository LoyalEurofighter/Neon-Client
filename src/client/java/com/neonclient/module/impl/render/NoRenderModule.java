package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;

/**
 * Render module: suppresses distracting visual overlays (fire overlay, hurt camera tilt).
 */
public class NoRenderModule extends Module {
    public final BooleanSetting noFireOverlay = addSetting(
            new BooleanSetting("NoFire", "Hide first-person fire overlay", true)
    );
    public final BooleanSetting noHurtCam = addSetting(
            new BooleanSetting("NoHurtCam", "Disable camera shake when taking damage", true)
    );

    public NoRenderModule() {
        super("NoRender", "Hides fire overlay and hurt camera tilt for clearer visibility", Category.RENDER);
    }
}
