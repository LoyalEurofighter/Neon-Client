package com.neonclient.module.impl.combat;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.InventoryUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;

/**
 * Krypton-inspired Combat module: automatically swaps to a hotbar Mace when falling
 * past the minimum height threshold and restores your previous weapon on landing.
 */
public class MaceSwapModule extends Module {
    private final NumberSetting minFall = addSetting(
            new NumberSetting("MinFall", "Minimum fall distance in blocks to equip Mace", 2.0, 1.0, 10.0, 0.5)
    );

    private int previousSlot = -1;

    public MaceSwapModule() {
        super("MaceSwap", "Automatically swaps to a hotbar Mace during smash falls", Category.COMBAT);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            return;
        }
        boolean fallingForSmash = !mc.player.isOnGround() && mc.player.fallDistance >= minFall.getFloat();
        if (fallingForSmash) {
            if (!mc.player.getMainHandStack().isOf(Items.MACE)) {
                int maceSlot = InventoryUtils.findHotbarItem(Items.MACE);
                if (maceSlot != -1) {
                    if (previousSlot == -1) {
                        previousSlot = mc.player.getInventory().getSelectedSlot();
                    }
                    mc.player.getInventory().setSelectedSlot(maceSlot);
                }
            }
        } else if (previousSlot != -1) {
            mc.player.getInventory().setSelectedSlot(previousSlot);
            previousSlot = -1;
        }
    }

    @Override
    protected void onDisable() {
        previousSlot = -1;
    }
}
