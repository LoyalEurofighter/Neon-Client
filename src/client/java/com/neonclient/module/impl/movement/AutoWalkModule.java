package com.neonclient.module.impl.movement;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import net.minecraft.client.MinecraftClient;

/**
 * Krypton-inspired Movement module: automatically walks forward (with optional auto-jump on obstacles).
 */
public class AutoWalkModule extends Module {
    private final BooleanSetting autoJump = addSetting(
            new BooleanSetting("AutoJump", "Automatically jump when colliding horizontally", false)
    );

    public AutoWalkModule() {
        super("AutoWalk", "Automatically holds forward movement", Category.MOVEMENT);
        setAutoDisableOnDisconnect(true);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            return;
        }
        mc.options.forwardKey.setPressed(true);
        if (autoJump.get() && mc.player.horizontalCollision && mc.player.isOnGround()) {
            mc.player.jump();
        }
    }

    @Override
    protected void onDisable() {
        MinecraftClient mc = getMc();
        if (mc != null) {
            mc.options.forwardKey.setPressed(false);
        }
    }
}
