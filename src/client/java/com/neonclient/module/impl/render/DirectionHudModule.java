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

/** Feature #24: Draggable compass bar (N / NE / E / SE / S / SW / W / NW) with yaw degree readout. */
public class DirectionHudModule extends Module {
    private static final String[] CARDINALS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

    public final BooleanSetting showDegrees = addSetting(new BooleanSetting("ShowDegrees", "Display exact yaw degrees", true));
    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "HudX", -1.0, -1.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "HudY", 6.0, 0.0, 1080.0, 1.0));

    public DirectionHudModule() {
        super("DirectionHUD", "Draggable compass bar showing cardinal heading and yaw degrees", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    public static double normalizeYaw(float yaw) {
        double y = yaw % 360.0;
        if (y < 0.0) y += 360.0;
        return y;
    }

    public static String getCardinal(float yaw) {
        double norm = normalizeYaw(yaw);
        int idx = (int) Math.floor((norm + 22.5) / 45.0) % 8;
        return CARDINALS[idx];
    }

    public int getWidgetWidth() { return 132; }
    public int getWidgetHeight() { return 20; }

    public int resolveX(MinecraftClient mc) {
        int saved = hudX.getInt();
        return saved >= 0 ? saved : Math.max(6, (mc.getWindow().getScaledWidth() - getWidgetWidth()) / 2);
    }

    public int resolveY(MinecraftClient mc) { return Math.max(0, hudY.getInt()); }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null) return;
        float yaw = (!preview && mc.player != null) ? mc.player.getYaw() : 180.0f;
        String cardinal = getCardinal(yaw);
        double deg = normalizeYaw(yaw);
        int idx = (int) Math.floor((deg + 22.5) / 45.0) % 8;
        String prevC = CARDINALS[(idx + 7) % 8];
        String nextC = CARDINALS[(idx + 1) % 8];

        int x = resolveX(mc);
        int y = resolveY(mc);
        int w = getWidgetWidth();
        int h = getWidgetHeight();
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;

        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, accent, false);
        String center = showDegrees.get()
                ? String.format(Locale.ROOT, "%s (%.0f°)", cardinal, deg)
                : cardinal;
        ctx.drawTextWithShadow(mc.textRenderer, prevC, x + 8, y + 6, 0xFF94A3B8);
        int cw = mc.textRenderer.getWidth(center);
        ctx.drawTextWithShadow(mc.textRenderer, center, x + (w - cw) / 2, y + 6, 0xFFF5F8FC);
        int nw = mc.textRenderer.getWidth(nextC);
        ctx.drawTextWithShadow(mc.textRenderer, nextC, x + w - nw - 8, y + 6, 0xFF94A3B8);
    }
}
