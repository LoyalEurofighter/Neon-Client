package com.neonclient.module.impl.misc;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.util.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

/**
 * SMP Utility: bind to any key to instantly swap to a hotbar Firework Rocket,
 * fire it (e.g. while gliding with Elytra), and swap back to your previous slot.
 */
public class KeyFireworkModule extends Module {
    public KeyFireworkModule() {
        super("KeyFirework", "Bind to a key to instantly fire a hotbar Firework Rocket and swap back", Category.MISC);
        setDrawn(false);
    }

    @Override
    protected void onEnable() {
        MinecraftClient mc = getMc();
        if (mc != null && mc.player != null && mc.interactionManager != null && mc.currentScreen == null) {
            if (mc.player.getOffHandStack().isOf(Items.FIREWORK_ROCKET)) {
                mc.interactionManager.interactItem(mc.player, Hand.OFF_HAND);
                mc.player.swingHand(Hand.OFF_HAND);
            } else {
                int rocketSlot = InventoryUtils.findHotbarItem(Items.FIREWORK_ROCKET);
                if (rocketSlot != -1) {
                    int prev = mc.player.getInventory().getSelectedSlot();
                    mc.player.getInventory().setSelectedSlot(rocketSlot);
                    mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                    mc.player.swingHand(Hand.MAIN_HAND);
                    mc.player.getInventory().setSelectedSlot(prev);
                }
            }
        }
        setEnabled(false);
    }
}
