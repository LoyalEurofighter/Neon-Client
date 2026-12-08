package com.neonclient.module.impl.combat;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.mixin.client.MinecraftClientAccessor;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import net.minecraft.client.MinecraftClient;

/**
 * Krypton-inspired Combat module: clears Minecraft's missed-swing attack delay.
 */
public class NoHitDelayModule extends Module {
    public NoHitDelayModule() {
        super("NoHitDelay", "Removes the 10-tick missed-swing attack delay", Category.COMBAT);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc != null) {
            ((MinecraftClientAccessor) mc).neon$setAttackCooldown(0);
        }
    }
}
