package com.neonclient.module.impl.world;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.hit.HitResult;

/**
 * Krypton-inspired World module: holds attack automatically while aiming at a block.
 */
public class AutoMineModule extends Module {
    public AutoMineModule() {
        super("AutoMine", "Automatically holds mine while aiming at a block", Category.WORLD);
        setAutoDisableOnDisconnect(true);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            return;
        }
        boolean lookingAtBlock = mc.crosshairTarget != null && mc.crosshairTarget.getType() == HitResult.Type.BLOCK;
        mc.options.attackKey.setPressed(lookingAtBlock);
    }

    @Override
    protected void onDisable() {
        MinecraftClient mc = getMc();
        if (mc != null) {
            mc.options.attackKey.setPressed(false);
        }
    }
}
