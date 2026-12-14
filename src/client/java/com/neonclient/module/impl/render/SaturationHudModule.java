package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.Locale;

/** Feature #26: Draggable HUD showing exact hunger & saturation bar / readout. */
public class SaturationHudModule extends Module {
    public final BooleanSetting showNumeric = addSetting(new BooleanSetting("ShowNumeric", "Show exact food and saturation numbers", true));
    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "HudX", -1.0, -1.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "HudY", -1.0, -1.0, 1080.0, 1.0));

    public SaturationHudModule() {
        super("SaturationHUD", "Displays exact hunger and hidden saturation level as a clean bar", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    public static float computeSaturationRatio(float saturationLevel) {
        return Math.max(0.0f, Math.min(1.0f, saturationLevel / 20.0f));
    }

    public static String formatLabel(int foodLevel, float saturationLevel) {
        return String.format(Locale.ROOT, "Food %d/20 · Sat %.1f", foodLevel, saturationLevel);
    }

    public int getWidgetWidth() { return 126; }
    public int getWidgetHeight() { return showNumeric.get() ? 22 : 12; }

    public int resolveX(MinecraftClient mc) {
        int saved = hudX.getInt();
        return saved >= 0 ? saved : Math.max(6, mc.getWindow().getScaledWidth() / 2 + 10);
    }

    public int resolveY(MinecraftClient mc) {
        int saved = hudY.getInt();
        return saved >= 0 ? saved : Math.max(6, mc.getWindow().getScaledHeight() - 62);
    }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null) return;
        int food = (!preview && mc.player != null) ? mc.player.getHungerManager().getFoodLevel() : 18;
        float sat = (!preview && mc.player != null) ? mc.player.getHungerManager().getSaturationLevel() : 12.4f;

        int x = resolveX(mc);
        int y = resolveY(mc);
        int w = getWidgetWidth();
        int h = getWidgetHeight();
        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, 0xFFF59E0B, false);

        int barX = x + 5;
        int barW = w - 10;
        int barY = showNumeric.get() ? y + 14 : y + 4;
        ctx.fill(barX, barY, barX + barW, barY + 4, 0x88080B10);
        int fillW = Math.round(barW * computeSaturationRatio(sat));
        ctx.fill(barX, barY, barX + fillW, barY + 4, 0xFFFBBF24);

        if (showNumeric.get()) {
            ctx.drawTextWithShadow(mc.textRenderer, formatLabel(food, sat), x + 5, y + 3, 0xFFFEF3C7);
        }
    }
}
