package com.neonclient.module.impl.combat;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Combat module: automatically equips armor pieces from inventory into empty
 * armor slots when no container/GUI screen is open.
 */
public class AutoArmorModule extends Module {
    private final NumberSetting delayTicks = addSetting(
            new NumberSetting("Delay", "Ticks between armor equip actions", 2.0, 0.0, 10.0, 1.0)
    );

    private int cooldown = 0;

    public AutoArmorModule() {
        super("AutoArmor", "Automatically equips armor pieces safely when no menu is open", Category.COMBAT);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            return;
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        for (int invIdx = 0; invIdx < 36; invIdx++) {
            ItemStack stack = mc.player.getInventory().getStack(invIdx);
            if (stack.isEmpty()) continue;

            EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
            if (equippable == null) continue;

            EquipmentSlot slot = equippable.slot();
            if (!slot.isArmorSlot()) continue;

            if (!mc.player.getEquippedStack(slot).isEmpty()) continue;

            int screenSlot = invIdx < 9 ? invIdx + 36 : invIdx;
            if (InventoryUtils.safeClickPlayerSlot(screenSlot, 0, SlotActionType.QUICK_MOVE)) {
                cooldown = delayTicks.getInt();
                return;
            }
        }
    }
}
