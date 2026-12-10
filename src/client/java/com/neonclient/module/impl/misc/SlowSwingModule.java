/*
 * Derived from Anubis (https://github.com/4ldenz/Anubis-client), Copyright (c) 4ldenz, licensed under GPL-3.0-only.
 * Ported to Neon Client (Yarn mappings, Neon settings) and modified. See THIRD_PARTY_NOTICES.md.
 */
package com.neonclient.module.impl.misc;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;

/** Client-side only: slows down (or speeds up) your own hand swing animation. */
public class SlowSwingModule extends Module {
    private final NumberSetting speed = addSetting(
            new NumberSetting("Speed", "Swing speed (below 1 = slower, above 1 = faster)", 0.25, 0.1, 2.0, 0.05)
    );

    public SlowSwingModule() {
        super("SlowSwing", "Control your hand swing animation speed (visual only)", Category.WIND);
    }

    /** Used by the LivingEntity mixin. */
    public int modifiedSwingDuration(int vanilla) {
        double s = Math.max(0.1, speed.get());
        return Math.max(1, (int) Math.round(vanilla / s));
    }
}
