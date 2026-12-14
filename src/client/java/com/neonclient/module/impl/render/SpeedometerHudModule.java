package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.InGameTickEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.Locale;

/** Feature #25: Draggable speedometer HUD displaying live movement speed in m/s and km/h. */
public class SpeedometerHudModule extends Module {
    public final BooleanSetting showKmh = addSetting(new BooleanSetting("ShowKmh", "Also display km/h alongside blocks/sec", true));
    public final BooleanSetting includeVertical = addSetting(new BooleanSetting("IncludeVertical", "Include Y-axis velocity in speed calculation", false));
    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "HudX", 6.0, 0.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "HudY", 174.0, 0.0, 1080.0, 1.0));

    private double lastX = Double.NaN;
    private double lastY = Double.NaN;
    private double lastZ = Double.NaN;
    private double smoothedBps = 0.0;

    public SpeedometerHudModule() {
        super("SpeedometerHUD", "Draggable movement speed readout in blocks/sec (m/s) and km/h", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    @Override
    protected void onDisable() {
        lastX = Double.NaN;
        smoothedBps = 0.0;
    }

    @Override
    protected void onDisconnect() {
        lastX = Double.NaN;
        smoothedBps = 0.0;
    }

    public static double computeBlocksPerSecond(double dx, double dy, double dz, boolean includeVertical) {
        double dist = includeVertical ? Math.sqrt(dx * dx + dy * dy + dz * dz) : Math.hypot(dx, dz);
        return dist * 20.0;
    }

    public static double toKmh(double blocksPerSecond) {
        return blocksPerSecond * 3.6;
    }

    public static String formatSpeed(double bps, boolean includeKmh) {
        if (includeKmh) {
            return String.format(Locale.ROOT, "Speed: %.2f m/s (%.1f km/h)", bps, toKmh(bps));
        }
        return String.format(Locale.ROOT, "Speed: %.2f m/s", bps);
    }

    @EventHandler
    private void onTick(InGameTickEvent event) {
        MinecraftClient mc = getMc();
        if (mc == null || mc.player == null) {
            lastX = Double.NaN;
            return;
        }
        double x = mc.player.getX();
        double y = mc.player.getY();
        double z = mc.player.getZ();
        if (!Double.isNaN(lastX)) {
            double instant = computeBlocksPerSecond(x - lastX, y - lastY, z - lastZ, includeVertical.get());
            smoothedBps = smoothedBps * 0.65 + instant * 0.35;
        }
        lastX = x;
        lastY = y;
        lastZ = z;
    }

    public int resolveX(MinecraftClient mc) { return Math.max(0, hudX.getInt()); }
    public int resolveY(MinecraftClient mc) { return Math.max(0, hudY.getInt()); }

    public int getWidgetWidth(MinecraftClient mc, boolean preview) {
        String text = formatSpeed(preview ? 5.61 : smoothedBps, showKmh.get());
        return (mc != null && mc.textRenderer != null ? mc.textRenderer.getWidth(text) : text.length() * 6) + 12;
    }

    public int getWidgetHeight() { return 16; }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null) return;
        String text = formatSpeed(preview ? 5.61 : smoothedBps, showKmh.get());
        int x = resolveX(mc);
        int y = resolveY(mc);
        int w = getWidgetWidth(mc, preview);
        int h = getWidgetHeight();
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;
        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, accent, false);
        ctx.drawTextWithShadow(mc.textRenderer, text, x + 6, y + 4, 0xFFF5F8FC);
    }
}
