package com.neonclient.module.impl.combat;

import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.util.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Krypton-inspired Combat utility: one-keybind swap between Chestplate and Elytra
 * from your inventory (strictly screen-guarded).
 */
public class ElytraSwapModule extends Module {
    private static final int CHEST_SCREEN_SLOT = 6;

    public ElytraSwapModule() {
        super("ElytraSwap", "One-keybind swap between Chestplate and Elytra", Category.COMBAT);
        setDrawn(false);
    }

    @Override
    protected void onEnable() {
        MinecraftClient mc = getMc();
        if (mc != null && mc.player != null && mc.currentScreen == null) {
            boolean wearingElytra = mc.player.getEquippedStack(EquipmentSlot.CHEST).isOf(Items.ELYTRA);
            int targetInvIdx = findSwapTarget(mc, !wearingElytra);
            if (targetInvIdx != -1) {
                int screenSlot = targetInvIdx < 9 ? targetInvIdx + 36 : targetInvIdx;
                if (InventoryUtils.safeClickPlayerSlot(screenSlot, 0, SlotActionType.PICKUP)) {
                    InventoryUtils.safeClickPlayerSlot(CHEST_SCREEN_SLOT, 0, SlotActionType.PICKUP);
                    if (!mc.player.currentScreenHandler.getCursorStack().isEmpty()) {
                        InventoryUtils.safeClickPlayerSlot(screenSlot, 0, SlotActionType.PICKUP);
                    }
                }
            }
        }
        setEnabled(false);
    }

    private static int findSwapTarget(MinecraftClient mc, boolean wantElytra) {
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;
            if (wantElytra) {
                if (stack.isOf(Items.ELYTRA)) return i;
            } else {
                if (stack.isOf(Items.ELYTRA)) continue;
                EquippableComponent eq = stack.get(DataComponentTypes.EQUIPPABLE);
                if (eq != null && eq.slot() == EquipmentSlot.CHEST) return i;
            }
        }
        return -1;
    }
}
