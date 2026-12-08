package com.neonclient.module.impl.misc;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.util.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;

/**
 * Krypton-inspired Misc utility: bind to any key to instantly swap to a hotbar
 * Ender Pearl, throw it, and swap back to your previous slot.
 */
public class KeyPearlModule extends Module {
    public KeyPearlModule() {
        super("KeyPearl", "Bind to a key to instantly throw a hotbar Ender Pearl and swap back", Category.MISC);
        setDrawn(false);
    }

    @Override
    protected void onEnable() {
        MinecraftClient mc = getMc();
        if (mc != null && mc.player != null && mc.interactionManager != null && mc.currentScreen == null) {
            int pearlSlot = InventoryUtils.findHotbarItem(Items.ENDER_PEARL);
            if (pearlSlot != -1) {
                int prev = mc.player.getInventory().getSelectedSlot();
                mc.player.getInventory().setSelectedSlot(pearlSlot);
                mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
                mc.player.swingHand(Hand.MAIN_HAND);
                mc.player.getInventory().setSelectedSlot(prev);
            }
        }
        setEnabled(false);
    }
}
