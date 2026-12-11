package com.neonclient.module.impl.render;

import com.neonclient.NeonClient;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.NumberSetting;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.effect.StatusEffectInstance;

import java.util.ArrayList;
import java.util.List;

/**
 * Draggable HUD widget listing active potion/status effects with amplifier and remaining timers.
 */
public class PotionHudModule extends Module {
    public final NumberSetting hudX = addSetting(new NumberSetting("HudX", "PotionHUD X offset (-1 = auto)", -1.0, -1.0, 1920.0, 1.0));
    public final NumberSetting hudY = addSetting(new NumberSetting("HudY", "PotionHUD Y offset (-1 = auto)", -1.0, -1.0, 1080.0, 1.0));

    public PotionHudModule() {
        super("PotionHUD", "Draggable HUD widget displaying active potion effects and timers", Category.RENDER);
        setDrawn(false);
        hudX.visibleWhen(() -> false);
        hudY.visibleWhen(() -> false);
    }

    public int resolveX(MinecraftClient mc) {
        int saved = hudX.getInt();
        return saved >= 0 ? saved : 6;
    }

    public int resolveY(MinecraftClient mc) {
        int saved = hudY.getInt();
        return saved >= 0 ? saved : 84;
    }

    public List<String> buildLines(MinecraftClient mc, boolean preview) {
        List<String> lines = new ArrayList<>();
        if (mc != null && mc.player != null) {
            for (StatusEffectInstance inst : mc.player.getStatusEffects()) {
                String name = inst.getEffectType().value().getName().getString();
                int amp = inst.getAmplifier();
                String ampStr = amp > 0 ? " " + toRoman(amp + 1) : "";
                String timeStr = inst.isInfinite() ? "INF" : formatTicks(inst.getDuration());
                lines.add(name + ampStr + "  " + timeStr);
            }
        }
        if (lines.isEmpty() && preview) {
            lines.add("Speed II  1:45");
            lines.add("Strength II  0:52");
        }
        return lines;
    }

    public int getWidgetWidth(MinecraftClient mc, boolean preview) {
        List<String> lines = buildLines(mc, preview);
        int maxW = 80;
        if (mc != null) {
            for (String line : lines) {
                maxW = Math.max(maxW, mc.textRenderer.getWidth(line));
            }
        }
        return maxW + 14;
    }

    public int getWidgetHeight(MinecraftClient mc, boolean preview) {
        List<String> lines = buildLines(mc, preview);
        return Math.max(1, lines.size()) * 11 + 8;
    }

    public void renderWidget(DrawContext ctx, MinecraftClient mc, NeonClient neon, boolean preview) {
        if (mc == null) {
            return;
        }
        List<String> lines = buildLines(mc, preview);
        if (lines.isEmpty()) {
            return;
        }
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        int accent = hud != null ? hud.accentColor.get() : 0xFFFF3344;
        int x = resolveX(mc);
        int y = resolveY(mc);
        int w = getWidgetWidth(mc, preview);
        int h = lines.size() * 11 + 8;

        RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, accent, false);
        for (int i = 0; i < lines.size(); i++) {
            ctx.drawTextWithShadow(mc.textRenderer, lines.get(i), x + 7, y + 4 + i * 11, 0xFFF5F8FC);
        }
    }

    private static String formatTicks(int ticks) {
        int sec = Math.max(0, ticks / 20);
        return (sec / 60) + ":" + String.format("%02d", sec % 60);
    }

    private static String toRoman(int level) {
        return switch (level) {
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(level);
        };
    }
}
