package com.neonclient.module.impl.combat;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import net.minecraft.client.MinecraftClient;

/**
 * Krypton-inspired Combat module: automatically jumps on the exact tick you take
 * damage while grounded (vanilla jump-reset knockback reduction).
 */
public class AutoJumpResetModule extends Module {
    public AutoJumpResetModule() {
        super("AutoJumpReset", "Jumps on hurt tick while grounded to naturally reduce knockback", Category.COMBAT);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            return;
        }
        if (mc.player.hurtTime == 9 && mc.player.isOnGround() && !mc.player.isSneaking() && !mc.player.isTouchingWater()) {
            mc.player.jump();
        }
    }
}
