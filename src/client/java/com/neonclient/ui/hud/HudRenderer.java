package com.neonclient.ui.hud;

import com.neonclient.NeonClient;
import com.neonclient.event.EventBus;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Module;
import com.neonclient.module.impl.render.HudModule;
import com.neonclient.util.RenderUtils;
import com.neonclient.util.TpsTracker;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Renders the F1/F3-aware Liquid Glass in-game HUD (Logo Watermark, sorted ArrayList,
 * Coordinates with Overworld/Nether conversion, FPS, Server TPS estimate, Ping, and active profile).
 */
public class HudRenderer {
    private static final int TEXT_COLOR = 0xFFF5F8FC;
    private static final int SUB_TEXT_COLOR = 0xFFBAC4D2;

    public HudRenderer(EventBus eventBus) {
        eventBus.subscribe(this);
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        NeonClient client = NeonClient.getInstance();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (client == null || mc == null || mc.player == null || mc.world == null) {
            return;
        }
        HudModule hud = client.getModuleManager().get(HudModule.class);
        if (hud == null || !hud.isEnabled()) {
            return;
        }
        renderAll(event.getContext(), mc, client, hud);
    }

    public void renderAll(DrawContext ctx, MinecraftClient mc, NeonClient client, HudModule hud) {
        TextRenderer tr = mc.textRenderer;
        int accent = hud.accentColor.get();
        int screenWidth = mc.getWindow().getScaledWidth();

        if (hud.watermark.get()) {
            String text = getWatermarkText(client);
            int x = hud.watermarkX.getInt();
            int y = hud.watermarkY.getInt();
            int logoSize = 14;
            int w = logoSize + tr.getWidth(text) + 14;
            int h = 19;
            RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, accent, false);
            RenderUtils.drawLogo(ctx, x + 5, y + 2, logoSize);
            ctx.drawTextWithShadow(tr, text, x + logoSize + 9, y + 6, TEXT_COLOR);
        }

        if (hud.coordinates.get()) {
            List<String> lines = getCoordLines(mc, hud.netherCoords.get());
            int x = hud.coordsX.getInt();
            int y = hud.coordsY.getInt();
            int maxW = 0;
            for (String line : lines) {
                maxW = Math.max(maxW, tr.getWidth(line));
            }
            int w = maxW + 12;
            int h = lines.size() * 11 + 6;
            RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, accent, false);
            for (int i = 0; i < lines.size(); i++) {
                int color = i == 0 ? TEXT_COLOR : SUB_TEXT_COLOR;
                ctx.drawTextWithShadow(tr, lines.get(i), x + 6, y + 4 + i * 11, color);
            }
        }

        if (hud.fps.get() || hud.tpsAndPing.get()) {
            String stats = getStatsText(mc, client.getTpsTracker(), hud.fps.get(), hud.tpsAndPing.get());
            if (!stats.isEmpty()) {
                int x = hud.statsX.getInt();
                int y = hud.statsY.getInt();
                int w = tr.getWidth(stats) + 12;
                int h = 16;
                RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, h, accent, false);
                ctx.drawTextWithShadow(tr, stats, x + 6, y + 4, TEXT_COLOR);
            }
        }

        if (hud.arrayList.get()) {
            renderArrayList(ctx, tr, client, screenWidth, accent);
        }
    }

    private void renderArrayList(DrawContext ctx, TextRenderer tr, NeonClient client, int screenWidth, int accent) {
        List<Module> enabled = new ArrayList<>();
        for (Module mod : client.getModuleManager().getEnabledModules()) {
            if (mod.isDrawn()) {
                enabled.add(mod);
            }
        }
        enabled.sort(Comparator.comparingInt((Module m) -> tr.getWidth(formatModuleLabel(m))).reversed());

        int y = 6;
        for (Module mod : enabled) {
            String label = formatModuleLabel(mod);
            int width = tr.getWidth(label) + 12;
            int x = screenWidth - width - 6;
            RenderUtils.drawLiquidGlassAccent(ctx, x, y, width, 13, accent, true);
            ctx.drawTextWithShadow(tr, label, x + 5, y + 3, TEXT_COLOR);
            y += 15;
        }
    }

    public static String formatModuleLabel(Module mod) {
        String suffix = mod.getHudSuffix();
        if (suffix != null && !suffix.isBlank()) {
            return mod.getName() + " [" + suffix + "]";
        }
        return mod.getName();
    }

    public static String getWatermarkText(NeonClient client) {
        String profile = client.getConfigManager() != null ? client.getConfigManager().getActiveProfile() : "default";
        return "Neon-Client  |  " + profile;
    }

    public static List<String> getCoordLines(MinecraftClient mc, boolean includeConverted) {
        List<String> lines = new ArrayList<>(2);
        if (mc.player == null || mc.world == null) {
            lines.add("XYZ: 0.0, 0.0, 0.0");
            return lines;
        }
        double x = mc.player.getX();
        double y = mc.player.getY();
        double z = mc.player.getZ();
        lines.add(String.format(Locale.ROOT, "XYZ: %.1f, %.1f, %.1f", x, y, z));

        if (includeConverted) {
            if (mc.world.getRegistryKey() == World.NETHER) {
                lines.add(String.format(Locale.ROOT, "Overworld: %.1f, %.1f", x * 8.0, z * 8.0));
            } else if (mc.world.getRegistryKey() == World.OVERWORLD) {
                lines.add(String.format(Locale.ROOT, "Nether: %.1f, %.1f", x / 8.0, z / 8.0));
            }
        }
        return lines;
    }

    public static String getStatsText(MinecraftClient mc, TpsTracker tpsTracker, boolean showFps, boolean showTpsPing) {
        StringBuilder sb = new StringBuilder();
        if (showFps) {
            sb.append("FPS: ").append(mc.getCurrentFps());
        }
        if (showTpsPing) {
            if (!sb.isEmpty()) {
                sb.append(" | ");
            }
            float tps = tpsTracker != null ? tpsTracker.getTps() : 20.0f;
            int ping = getPlayerPing(mc);
            sb.append(String.format(Locale.ROOT, "TPS: %.1f | Ping: %dms", tps, ping));
        }
        return sb.toString();
    }

    private static int getPlayerPing(MinecraftClient mc) {
        if (mc.getNetworkHandler() == null || mc.player == null) {
            return 0;
        }
        PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry != null ? entry.getLatency() : 0;
    }
}
