package com.neonclient.module.impl.player;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.ChatUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Feature #50: One-press container & inventory quick-sorter (orders slots alphabetically by item ID). */
public class QuickSortModule extends Module {
    public final NumberSetting clicksPerTick = addSetting(
            new NumberSetting("ClicksPerTick", "Maximum slot swaps per tick while sorting", 4.0, 1.0, 16.0, 1.0)
    );

    private boolean activeSort = false;

    public QuickSortModule() {
        super("QuickSort", "Sorts open container or main inventory slots by item ID when toggled", Category.PLAYER);
        setDrawn(false);
    }

    @Override
    protected void onEnable() {
        activeSort = true;
    }

    @Override
    protected void onDisable() {
        activeSort = false;
    }

    public static List<String> sortItemKeys(List<String> keys) {
        List<String> out = new ArrayList<>(keys);
        out.sort(Comparator.comparing((String s) -> s == null || s.isEmpty()).thenComparing(s -> s == null ? "" : s));
        return out;
    }

    @EventHandler
    private void onTick(InGameTickEvent.Post event) {
        if (!activeSort) return;
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null || mc.interactionManager == null) {
            setEnabled(false);
            return;
        }
        ScreenHandler handler = mc.player.currentScreenHandler;
        if (handler == null) {
            setEnabled(false);
            return;
        }

        // Determine target range: if a container is open, sort container slots; otherwise sort main inventory (9..35)
        int start = handler == mc.player.playerScreenHandler ? 9 : 0;
        int end = handler == mc.player.playerScreenHandler
                ? Math.min(36, handler.slots.size())
                : Math.max(0, handler.slots.size() - 36);
        if (end <= start) {
            setEnabled(false);
            return;
        }

        int budget = Math.max(1, clicksPerTick.getInt());
        int performed = 0;
        for (int i = start; i < end && performed < budget; i++) {
            int bestIdx = i;
            String bestKey = slotKey(handler.slots.get(i));
            for (int j = i + 1; j < end; j++) {
                String k = slotKey(handler.slots.get(j));
                if (compareKeys(k, bestKey) < 0) {
                    bestKey = k;
                    bestIdx = j;
                }
            }
            if (bestIdx != i && !bestKey.isEmpty()) {
                mc.interactionManager.clickSlot(handler.syncId, bestIdx, 0, SlotActionType.PICKUP, mc.player);
                mc.interactionManager.clickSlot(handler.syncId, i, 0, SlotActionType.PICKUP, mc.player);
                if (!handler.getCursorStack().isEmpty()) {
                    mc.interactionManager.clickSlot(handler.syncId, bestIdx, 0, SlotActionType.PICKUP, mc.player);
                }
                performed++;
            }
        }
        if (performed == 0) {
            ChatUtils.info("QuickSort complete.");
            setEnabled(false);
        }
    }

    private static String slotKey(Slot slot) {
        ItemStack st = slot.getStack();
        if (st == null || st.isEmpty()) return "";
        return Registries.ITEM.getId(st.getItem()).toString();
    }

    private static int compareKeys(String a, String b) {
        boolean ea = a == null || a.isEmpty();
        boolean eb = b == null || b.isEmpty();
        if (ea && eb) return 0;
        if (ea) return 1;
        if (eb) return -1;
        return a.compareTo(b);
    }
}
