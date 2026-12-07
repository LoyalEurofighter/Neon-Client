package com.neonclient.module.impl.movement;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;

/**
 * Tier 3 Movement module: adjusts {@link EntityAttributes#STEP_HEIGHT} cleanly
 * and restores the vanilla default (0.6) on disable.
 */
public class StepModule extends Module {
    private static final double DEFAULT_STEP_HEIGHT = 0.6;

    private final NumberSetting height = addSetting(
            new NumberSetting("Height", "Step height in blocks", 1.0, 0.6, 2.5, 0.1)
    );

    public StepModule() {
        super("Step", "Increases player step height via EntityAttributes.STEP_HEIGHT", Category.MOVEMENT);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        applyStepHeight(height.get());
    }

    @Override
    protected void onDisable() {
        applyStepHeight(DEFAULT_STEP_HEIGHT);
    }

    private void applyStepHeight(double value) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            return;
        }
        EntityAttributeInstance attr = mc.player.getAttributeInstance(EntityAttributes.STEP_HEIGHT);
        if (attr != null) {
            attr.setBaseValue(value);
        }
    }

    @Override
    public String getHudSuffix() {
        return String.format("%.1f", height.get());
    }
}
