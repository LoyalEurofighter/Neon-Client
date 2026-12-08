package com.neonclient.module.impl.misc;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.util.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

/**
 * Krypton-inspired Misc utility: bind to any key to instantly swap to a hotbar
 * Wind Charge, launch it, and swap back to your previous slot.
 */
public class KeyWindChargeModule extends Module {
    public KeyWindChargeModule() {
        super("KeyWindCharge", "Bind to a key to instantly throw a hotbar Wind Charge and swap back", Category.MISC);
        setDrawn(false);
    }

    @Override
    protected void onEnable() {
        MinecraftClient mc = getMc();
        if (mc != null && mc.player != null && mc.interactionManager != null && mc.currentScreen == null) {
            int slot = InventoryUtils.findHotbarItem(Items.WIND_CHARGE);
            if (slot != -1) {
                int prev = mc.player.getInventory().getSelectedSlot();
                mc.player.getInventory().setSelectedSlot(slot);
                mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                mc.player.swingHand(Hand.MAIN_HAND);
                mc.player.getInventory().setSelectedSlot(prev);
            }
        }
        setEnabled(false);
    }
}
