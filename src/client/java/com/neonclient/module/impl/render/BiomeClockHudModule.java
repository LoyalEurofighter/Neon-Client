package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.BlockPos;

import java.util.Locale;

/** Feature #22: Draggable HUD widget showing current biome, Minecraft day/clock time, and moon phase. */
public class BiomeClockHudModule extends Module {
    private static final String[] MOON_PHASES = {
            "Full Moon", "Waning Gibbous", "Last Quarter", "Waning Crescent",
            "New Moon", "Waxing Crescent", "First Quarter", "Waxing Gibbous"
    };

    public final BooleanSetting showBiome = addSetting(new BooleanSetting("ShowBiome", "Display current biome name", true));
    public final BooleanSetting showClock = addSetting(new BooleanSetting("ShowClock", "Display in-game day and 24h time", true));
    public final BooleanSetting showMoonPhase = addSetting(new BooleanSetting("ShowMoonPhase", "Display current moon phase", true));
    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "HudX", 6.0, 0.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "HudY", 62.0, 0.0, 1080.0, 1.0));

    public BiomeClockHudModule() {
        super("BiomeClockHUD", "Draggable HUD showing current biome, local day/time, and moon phase", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    public static String formatWorldClock(long timeOfDay) {
        long day = Math.max(0L, timeOfDay / 24000L);
        long ticks = ((timeOfDay % 24000L) + 24000L) % 24000L;
        int totalMinutes = (int) (((ticks + 6000L) % 24000L) * 60L / 1000L);
        int hours = (totalMinutes / 60) % 24;
        int minutes = totalMinutes % 60;
        return String.format(Locale.ROOT, "Day %d · %02d:%02d", day, hours, minutes);
    }

    public static String formatMoonPhase(long timeOfDay) {
        int idx = (int) (Math.floorMod(timeOfDay / 24000L, 8L));
        return MOON_PHASES[idx];
    }

    public static String prettifyBiomeId(String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return "Unknown";
        }
        String path = rawId.contains(":") ? rawId.substring(rawId.indexOf(':') + 1) : rawId;
        String[] parts = path.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.isEmpty() ? "Unknown" : sb.toString();
    }

    public int resolveX(MinecraftClient mc) { return Math.max(0, hudX.getInt()); }
    public int resolveY(MinecraftClient mc) { return Math.max(0, hudY.getInt()); }

    private String buildText(MinecraftClient mc, boolean preview) {
        StringBuilder sb = new StringBuilder();
        if (showBiome.get()) {
            String biome = "Plains";
            if (!preview && mc != null && mc.world != null && mc.player != null) {
                BlockPos pos = mc.player.getBlockPos();
                var entry = mc.world.getBiome(pos);
                biome = entry.getKey().map(k -> prettifyBiomeId(k.getValue().toString())).orElse("Unknown");
            }
            sb.append(biome);
        }
        long tod = (!preview && mc != null && mc.world != null) ? mc.world.getTimeOfDay() : 6000L;
        if (showClock.get()) {
            if (!sb.isEmpty()) sb.append(" | ");
            sb.append(formatWorldClock(tod));
        }
        if (showMoonPhase.get()) {
            if (!sb.isEmpty()) sb.append(" | ");
            sb.append(formatMoonPhase(tod));
        }
        return sb.isEmpty() ? "BiomeClock" : sb.toString();
    }

    public int getWidgetWidth(MinecraftClient mc, boolean preview) {
        String text = buildText(mc, preview);
        return (mc != null && mc.textRenderer != null ? mc.textRenderer.getWidth(text) : text.length() * 6) + 12;
    }

    public int getWidgetHeight() { return 16; }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null) return;
        String text = buildText(mc, preview);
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
