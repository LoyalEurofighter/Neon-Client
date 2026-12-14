package com.neonclient.module.impl.player;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;

/**
 * Player module: automatically switches to food in the hotbar and eats when
 * hunger or health drops below configured thresholds, then restores the previous slot.
 */
public class AutoEatModule extends Module {
    private final NumberSetting minHunger = addSetting(
            new NumberSetting("MinHunger", "Start eating when hunger <= this value", 14.0, 2.0, 19.0, 1.0)
    );
    private final NumberSetting minHealth = addSetting(
            new NumberSetting("MinHealth", "Also eat if health <= this value", 10.0, 2.0, 19.0, 1.0)
    );

    private boolean eating = false;
    private int previousSlot = -1;

    public AutoEatModule() {
        super("AutoEat", "Automatically eats hotbar food when hunger or health is low", Category.PLAYER);
        setAutoDisableOnDisconnect(true);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            stopEating(mc);
            return;
        }

        int hunger = mc.player.getHungerManager().getFoodLevel();
        float health = mc.player.getHealth();
        boolean lowHealth = health <= minHealth.getFloat();

        int foodSlot = -1;
        if (lowHealth) {
            // Prefer Golden Apple / Enchanted Golden Apple when low on health (can be eaten even at 20 hunger)
            foodSlot = InventoryUtils.findHotbarSlot(stack -> !stack.isEmpty()
                    && (stack.isOf(net.minecraft.item.Items.GOLDEN_APPLE)
                    || stack.isOf(net.minecraft.item.Items.ENCHANTED_GOLDEN_APPLE)));
        }
        boolean hasAlwaysEdible = foodSlot != -1;
        if (!shouldEat(hunger, minHunger.getInt(), health, minHealth.getFloat(), hasAlwaysEdible)) {
            stopEating(mc);
            return;
        }

        if (foodSlot == -1) {
            foodSlot = InventoryUtils.findHotbarSlot(stack -> !stack.isEmpty() && stack.contains(DataComponentTypes.FOOD));
        }
        if (foodSlot == -1) {
            stopEating(mc);
            return;
        }

        if (!eating) {
            previousSlot = mc.player.getInventory().getSelectedSlot();
            eating = true;
        }
        mc.player.getInventory().setSelectedSlot(foodSlot);
        mc.options.useKey.setPressed(true);
    }

    public static boolean shouldEat(int hunger, int minHunger, float health, float minHealth, boolean hasAlwaysEdible) {
        if (hunger <= minHunger) {
            return true;
        }
        if (health <= minHealth) {
            return hasAlwaysEdible || hunger < 20;
        }
        return false;
    }

    private void stopEating(MinecraftClient mc) {
        if (!eating) {
            return;
        }
        eating = false;
        if (mc != null) {
            mc.options.useKey.setPressed(false);
            if (mc.player != null && previousSlot >= 0 && previousSlot < 9) {
                mc.player.getInventory().setSelectedSlot(previousSlot);
            }
        }
        previousSlot = -1;
    }

    @Override
    protected void onDisable() {
        stopEating(getMc());
    }

    @Override
    protected void onDisconnect() {
        eating = false;
        previousSlot = -1;
    }
}
