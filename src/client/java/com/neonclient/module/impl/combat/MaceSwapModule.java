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
 * Combat module: automatically swaps to a hotbar Mace when falling
 * past the minimum height threshold and restores your previous weapon on landing.
 */
public class MaceSwapModule extends Module {
    private final NumberSetting minFall = addSetting(
            new NumberSetting("MinFall", "Minimum fall distance in blocks to equip Mace", 2.0, 1.0, 10.0, 0.5)
    );
    private final NumberSetting swapDelayMs = addSetting(
            new NumberSetting("SwapDelayMs", "Minimum delay between slot swaps (ms) for anticheat pacing", 75.0, 0.0, 300.0, 25.0)
    );

    private int previousSlot = -1;
    private long lastSwapMs = 0L;

    public MaceSwapModule() {
        super("MaceSwap", "Automatically swaps to a hotbar Mace during smash falls", Category.COMBAT);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Pre event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.currentScreen != null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastSwapMs < swapDelayMs.getInt()) {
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
                    lastSwapMs = now;
                }
            }
        } else if (previousSlot != -1) {
            mc.player.getInventory().setSelectedSlot(previousSlot);
            previousSlot = -1;
            lastSwapMs = now;
        }
    }

    @Override
    protected void onDisable() {
        previousSlot = -1;
        lastSwapMs = 0L;
    }
}
