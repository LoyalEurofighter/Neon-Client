package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Draggable HUD widget showing remaining Totems of Undying, Ender Pearls, and Wind Charges
 * across the player's inventory and offhand.
 */
public class ItemCounterHudModule extends Module {
    private static final int ENTRY_W = 34;
    private static final int PANEL_H = 22;

    public final BooleanSetting totems = addSetting(new BooleanSetting("Totems", "Count Totems of Undying", true));
    public final BooleanSetting pearls = addSetting(new BooleanSetting("Pearls", "Count Ender Pearls", true));
    public final BooleanSetting windCharges = addSetting(new BooleanSetting("WindCharges", "Count Wind Charges", true));

    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "ItemCounter X offset (-1 = auto)", -1.0, -1.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "ItemCounter Y offset (-1 = auto)", -1.0, -1.0, 1080.0, 1.0));

    public ItemCounterHudModule() {
        super("ItemCounterHUD", "Draggable HUD counter for Totems, Ender Pearls, and Wind Charges", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    private List<Item> trackedItems() {
        List<Item> list = new ArrayList<>(3);
        if (totems.get()) list.add(Items.TOTEM_OF_UNDYING);
        if (pearls.get()) list.add(Items.ENDER_PEARL);
        if (windCharges.get()) list.add(Items.WIND_CHARGE);
        return list;
    }

    public int getWidgetWidth() {
        int count = Math.max(1, trackedItems().size());
        return count * ENTRY_W + 8;
    }

    public int getWidgetHeight() {
        return PANEL_H;
    }

    public int resolveX(MinecraftClient mc) {
        int saved = hudX.getInt();
        return saved >= 0 ? saved : Math.max(6, mc.getWindow().getScaledWidth() / 2 - getWidgetWidth() - 100);
    }

    public int resolveY(MinecraftClient mc) {
        int saved = hudY.getInt();
        return saved >= 0 ? saved : Math.max(6, mc.getWindow().getScaledHeight() - PANEL_H - 6);
    }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null) {
            return;
        }
        List<Item> items = trackedItems();
        if (items.isEmpty()) {
            return;
        }

        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;
        int x = resolveX(mc);
        int y = resolveY(mc);
        int w = getWidgetWidth();

        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, PANEL_H, accent, false);

        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            int ex = x + 4 + i * ENTRY_W;
            int count = countItem(mc, item);
            ctx.drawItem(new ItemStack(item), ex, y + 3);
            int color = count == 0 ? 0xFFEF4444 : (count <= 2 ? 0xFFF59E0B : 0xFFF5F8FC);
            ctx.drawTextWithShadow(mc.textRenderer, String.valueOf(count), ex + 18, y + 7, color);
        }
    }

    private static int countItem(MinecraftClient mc, Item target) {
        if (mc.player == null) {
            return 0;
        }
        int total = 0;
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            ItemStack s = mc.player.getInventory().getStack(i);
            if (!s.isEmpty() && s.isOf(target)) {
                total += s.getCount();
            }
        }
        return total;
    }
}
