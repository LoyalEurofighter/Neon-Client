package com.neonclient.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;

import java.util.function.Predicate;

/**
 * Safe inventory helpers that respect open screens to avoid container desyncs.
 */
public final class InventoryUtils {
    private InventoryUtils() {
    }

    public static int findHotbarSlot(Predicate<ItemStack> predicate) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null) {
            return -1;
        }
        for (int i = 0; i < 9; i++) {
            if (predicate.test(mc.player.getInventory().getStack(i))) {
                return i;
            }
        }
        return -1;
    }

    public static int findHotbarItem(Item item) {
        return findHotbarSlot(stack -> !stack.isEmpty() && stack.isOf(item));
    }

    /**
     * Safely invokes {@code clickSlot} only when no container/GUI screen is open.
     */
    public static boolean safeClickPlayerSlot(int slot, int button, SlotActionType actionType) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.interactionManager == null) {
            return false;
        }
        if (mc.currentScreen != null) {
            return false;
        }
        mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, slot, button, actionType, mc.player);
        return true;
    }
}
