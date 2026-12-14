package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/**
 * Draggable HUD widget showing equipped armor pieces with durability bars and optional percentages.
 */
public class ArmorHudModule extends Module {
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final int SLOT_W = 24;
    private static final int PANEL_H = 34;

    public final BooleanSetting showPercent = addSetting(
            new BooleanSetting("ShowPercent", "Show durability percentage under each armor piece", true)
    );
    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "ArmorHUD X offset (-1 = auto)", -1.0, -1.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "ArmorHUD Y offset (-1 = auto)", -1.0, -1.0, 1080.0, 1.0));

    public ArmorHudModule() {
        super("ArmorHUD", "Draggable HUD widget displaying armor durability bars and percentages", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    public int getWidgetWidth() {
        return ARMOR_SLOTS.length * SLOT_W + 8;
    }

    public int getWidgetHeight() {
        return showPercent.get() ? PANEL_H : 26;
    }

    public int resolveX(MinecraftClient mc) {
        int saved = hudX.getInt();
        return saved >= 0 ? saved : Math.max(6, mc.getWindow().getScaledWidth() / 2 + 100);
    }

    public int resolveY(MinecraftClient mc) {
        int saved = hudY.getInt();
        return saved >= 0 ? saved : Math.max(6, mc.getWindow().getScaledHeight() - getWidgetHeight() - 6);
    }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null) {
            return;
        }
        ItemStack[] stacks = new ItemStack[4];
        boolean anyEquipped = false;
        if (mc.player != null) {
            for (int i = 0; i < 4; i++) {
                stacks[i] = mc.player.getEquippedStack(ARMOR_SLOTS[i]);
                if (!stacks[i].isEmpty()) {
                    anyEquipped = true;
                }
            }
        }
        if (!anyEquipped) {
            if (!preview) {
                return;
            }
            stacks[0] = new ItemStack(Items.NETHERITE_HELMET);
            stacks[1] = new ItemStack(Items.NETHERITE_CHESTPLATE);
            stacks[2] = new ItemStack(Items.NETHERITE_LEGGINGS);
            stacks[3] = new ItemStack(Items.NETHERITE_BOOTS);
        }

        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;
        int x = resolveX(mc);
        int y = resolveY(mc);
        int w = getWidgetWidth();
        int h = getWidgetHeight();

        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, accent, false);

        for (int i = 0; i < 4; i++) {
            ItemStack stack = stacks[i];
            int sx = x + 4 + i * SLOT_W;
            int sy = y + 3;
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            ctx.drawItem(stack, sx + 4, sy);
            if (stack.isDamageable()) {
                int max = Math.max(1, stack.getMaxDamage());
                int rem = Math.max(0, max - stack.getDamage());
                float pct = rem / (float) max;
                int barColor = pct > 0.5f ? 0xFF22C55E : (pct > 0.25f ? 0xFFF59E0B : 0xFFEF4444);
                int barX = sx + 2;
                int barY = sy + 17;
                int barW = SLOT_W - 4;
                ctx.fill(barX, barY, barX + barW, barY + 2, 0x88080B10);
                ctx.fill(barX, barY, barX + Math.round(barW * pct), barY + 2, barColor);
                if (showPercent.get()) {
                    String txt = Math.round(pct * 100.0f) + "%";
                    int tw = mc.textRenderer.getWidth(txt);
                    ctx.drawTextWithShadow(mc.textRenderer, txt, sx + (SLOT_W - tw) / 2, sy + 21, barColor);
                }
            }
        }
    }
}
