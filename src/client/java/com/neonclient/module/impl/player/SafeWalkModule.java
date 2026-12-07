package com.neonclient.module.impl.player;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Tier 2 Player module: prevents walking off block ledges via {@code clipAtLedge}.
 * Foundation for Scaffold.
 */
public class SafeWalkModule extends Module {
    private final BooleanSetting onlyOnGround = addSetting(
            new BooleanSetting("OnlyOnGround", "Only prevent ledge walk-off while standing on the ground", true)
    );

    public SafeWalkModule() {
        super("SafeWalk", "Prevents walking off block edges without sneaking", Category.PLAYER);
    }

    public boolean shouldClipAtLedge(PlayerEntity player) {
        if (!isEnabled() || player == null) {
            return false;
        }
        if (onlyOnGround.get() && !player.isOnGround()) {
            return false;
        }
        return true;
    }
}
