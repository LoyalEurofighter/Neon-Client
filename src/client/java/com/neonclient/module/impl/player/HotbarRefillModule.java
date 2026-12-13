package com.neonclient.module.impl.player;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;

/** Feature #48: Automatically refills depleted hotbar slots from matching stacks in your main inventory. */
public class HotbarRefillModule extends Module {
    public final NumberSetting threshold = addSetting(
            new NumberSetting("Threshold", "Refill when hotbar stack drops to this count or fewer", 16.0, 1.0, 48.0, 1.0)
    );
    public final NumberSetting cooldownTicks = addSetting(
            new NumberSetting("CooldownTicks", "Ticks between inventory refill clicks", 6.0, 1.0, 20.0, 1.0)
    );

    private final Item[] lastHotbarItems = new Item[9];
    private int cooldown = 0;

    public HotbarRefillModule() {
        super("HotbarRefill", "Auto-refills depleted hotbar stacks from matching items in inventory", Category.PLAYER);
    }

    @Override
    protected void onDisable() {
        cooldown = 0;
        java.util.Arrays.fill(lastHotbarItems, null);
    }

    public static boolean shouldRefillStack(int count, int maxCount, int threshold) {
        if (maxCount <= 1) return false;
        return count > 0 && count <= Math.min(threshold, maxCount - 1);
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.interactionManager == null || mc.currentScreen != null) {
            return;
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        int syncId = mc.player.playerScreenHandler.syncId;
        int limit = threshold.getInt();
        for (int hotbar = 0; hotbar < 9; hotbar++) {
            ItemStack current = mc.player.getInventory().getStack(hotbar);
            Item wanted = !current.isEmpty() ? current.getItem() : lastHotbarItems[hotbar];
            if (!current.isEmpty()) {
                lastHotbarItems[hotbar] = current.getItem();
            }
            if (wanted == null) continue;

            boolean needsRefill = current.isEmpty() || shouldRefillStack(current.getCount(), current.getMaxCount(), limit);
            if (!needsRefill) continue;

            for (int invSlot = 9; invSlot < 36; invSlot++) {
                ItemStack candidate = mc.player.getInventory().getStack(invSlot);
                if (!candidate.isEmpty() && candidate.getItem() == wanted) {
                    mc.interactionManager.clickSlot(syncId, invSlot, hotbar, SlotActionType.SWAP, mc.player);
                    if (!current.isEmpty()) {
                        // Also stack-merge by quick-moving the swapped remainder if needed
                        mc.interactionManager.clickSlot(syncId, invSlot, 0, SlotActionType.QUICK_MOVE, mc.player);
                    }
                    cooldown = Math.max(1, cooldownTicks.getInt());
                    return;
                }
            }
        }
    }
}
