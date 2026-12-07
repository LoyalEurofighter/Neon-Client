package com.neonclient.module.impl.render;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.EnumSetting;

/**
 * Tier 1 Render module: full brightness without mutating clamped {@code SimpleOption} gamma.
 * Hooked cleanly via {@link com.neonclient.mixin.client.LightmapTextureManagerMixin}.
 */
public class FullbrightModule extends Module {
    public enum Mode {
        LIGHTMAP
    }

    private final EnumSetting<Mode> mode = addSetting(
            new EnumSetting<>("Mode", "Brightness override strategy", Mode.LIGHTMAP)
    );

    public FullbrightModule() {
        super("Fullbright", "Makes dark areas fully bright via lightmap gamma override", Category.RENDER);
    }

    @Override
    public String getHudSuffix() {
        return mode.get().name();
    }
}
