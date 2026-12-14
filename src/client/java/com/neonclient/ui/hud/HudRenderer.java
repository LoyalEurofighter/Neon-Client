package com.neonclient.ui.hud;

import com.neonclient.NeonClient;
import com.neonclient.event.EventBus;
import com.neonclient.event.EventHandler;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.module.Module;
import com.neonclient.module.impl.render.ArmorHudModule;
import com.neonclient.module.impl.render.BiomeClockHudModule;
import com.neonclient.module.impl.render.CombatStatsHudModule;
import com.neonclient.module.impl.render.DirectionHudModule;
import com.neonclient.module.impl.render.DurabilityAlertModule;
import com.neonclient.module.impl.render.HorseStatsHudModule;
import com.neonclient.module.impl.render.HudModule;
import com.neonclient.module.impl.render.ItemCounterHudModule;
import com.neonclient.module.impl.render.KeystrokesHudModule;
import com.neonclient.module.impl.render.MaceHudModule;
import com.neonclient.module.impl.render.PaperDollModule;
import com.neonclient.module.impl.render.PotionHudModule;
import com.neonclient.module.impl.render.RadarHudModule;
import com.neonclient.module.impl.render.SaturationHudModule;
import com.neonclient.module.impl.render.SpeedometerHudModule;
import com.neonclient.module.impl.render.TargetHudModule;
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
 * Renders all registered {@link HudElement} widgets and the right-aligned ArrayList on
 * {@link Render2DEvent} (automatically respecting F1, F3, and Panic module disable).
 */
public class HudRenderer {
    private static final int TEXT_COLOR = 0xFFF5F8FC;
    private static final int SUB_TEXT_COLOR = 0xFFBAC4D2;

    private final HudRegistry registry = new HudRegistry();

    public HudRenderer(EventBus eventBus) {
        eventBus.subscribe(this);
        registerBuiltInElements();
    }

    public HudRegistry getRegistry() {
        return registry;
    }

    private void registerBuiltInElements() {
        registry.register(new WatermarkElement());
        registry.register(new CoordsElement());
        registry.register(new StatsElement());
        registry.register(new TargetHudElement());
        registry.register(new ArmorHudElement());
        registry.register(new PotionHudElement());
        registry.register(new ItemCounterHudElement());
        registry.register(new CombatStatsHudElement());
        registry.register(new MaceHudElement());
        registry.register(new RadarHudElement());
        registry.register(new DurabilityAlertElement());
        registry.register(new PaperDollElement());
        registry.register(new BiomeClockHudElement());
        registry.register(new KeystrokesHudElement());
        registry.register(new DirectionHudElement());
        registry.register(new SpeedometerHudElement());
        registry.register(new SaturationHudElement());
        registry.register(new HorseStatsHudElement());
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        NeonClient client = NeonClient.getInstance();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (client == null || mc == null || mc.player == null || mc.world == null) {
            return;
        }
        renderLive(event.getContext(), mc, client);
    }

    /** Renders all currently visible HUD elements + ArrayList during live gameplay. */
    public void renderLive(DrawContext ctx, MinecraftClient mc, NeonClient client) {
        for (HudElement element : registry.getElements()) {
            if (element.isVisible(mc, client)) {
                element.render(ctx, mc, client, false);
            }
        }
        HudModule hud = client.getModuleManager().get(HudModule.class);
        if (hud != null && hud.isEnabled() && hud.arrayList.get()) {
            renderArrayList(ctx, mc.textRenderer, client, mc.getWindow().getScaledWidth(), hud.accentColor.get());
        }
    }

    /** Renders all editable HUD elements (with previews where needed) inside {@link HudEditorScreen}. */
    public void renderEditorPreview(DrawContext ctx, MinecraftClient mc, NeonClient client) {
        for (HudElement element : registry.getElements()) {
            if (element.isEditable(mc, client)) {
                element.render(ctx, mc, client, true);
            }
        }
        HudModule hud = client.getModuleManager().get(HudModule.class);
        if (hud != null && hud.isEnabled() && hud.arrayList.get()) {
            renderArrayList(ctx, mc.textRenderer, client, mc.getWindow().getScaledWidth(), hud.accentColor.get());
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

    // ── Built-in HudElement implementations ──────────────────────────────────

    private static HudModule hud(NeonClient client) {
        return client != null ? client.getModuleManager().get(HudModule.class) : null;
    }

    private static final class WatermarkElement implements HudElement {
        @Override
        public String getId() {
            return "watermark";
        }

        @Override
        public String getDisplayName() {
            return "Watermark";
        }

        @Override
        public int getX(MinecraftClient mc) {
            HudModule h = hud(NeonClient.getInstance());
            return h != null ? h.watermarkX.getInt() : 6;
        }

        @Override
        public int getY(MinecraftClient mc) {
            HudModule h = hud(NeonClient.getInstance());
            return h != null ? h.watermarkY.getInt() : 6;
        }

        @Override
        public void setPosition(int x, int y) {
            HudModule h = hud(NeonClient.getInstance());
            if (h != null) {
                h.watermarkX.set((double) x);
                h.watermarkY.set((double) y);
            }
        }

        @Override
        public int getWidth(MinecraftClient mc, NeonClient client) {
            return 14 + mc.textRenderer.getWidth(getWatermarkText(client)) + 14;
        }

        @Override
        public int getHeight(MinecraftClient mc, NeonClient client) {
            return 19;
        }

        @Override
        public boolean isVisible(MinecraftClient mc, NeonClient client) {
            HudModule h = hud(client);
            return h != null && h.isEnabled() && h.watermark.get();
        }

        @Override
        public boolean isEditable(MinecraftClient mc, NeonClient client) {
            HudModule h = hud(client);
            return h != null && h.watermark.get();
        }

        @Override
        public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) {
            HudModule h = hud(client);
            if (h == null) return;
            String text = getWatermarkText(client);
            int x = h.watermarkX.getInt();
            int y = h.watermarkY.getInt();
            int logoSize = 14;
            int w = logoSize + mc.textRenderer.getWidth(text) + 14;
            RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, 19, h.accentColor.get(), false);
            RenderUtils.drawLogo(ctx, x + 5, y + 2, logoSize);
            ctx.drawTextWithShadow(mc.textRenderer, text, x + logoSize + 9, y + 6, TEXT_COLOR);
        }
    }

    private static final class CoordsElement implements HudElement {
        @Override
        public String getId() {
            return "coords";
        }

        @Override
        public String getDisplayName() {
            return "Coordinates";
        }

        @Override
        public int getX(MinecraftClient mc) {
            HudModule h = hud(NeonClient.getInstance());
            return h != null ? h.coordsX.getInt() : 6;
        }

        @Override
        public int getY(MinecraftClient mc) {
            HudModule h = hud(NeonClient.getInstance());
            return h != null ? h.coordsY.getInt() : 30;
        }

        @Override
        public void setPosition(int x, int y) {
            HudModule h = hud(NeonClient.getInstance());
            if (h != null) {
                h.coordsX.set((double) x);
                h.coordsY.set((double) y);
            }
        }

        @Override
        public int getWidth(MinecraftClient mc, NeonClient client) {
            HudModule h = hud(client);
            List<String> lines = getCoordLines(mc, h != null && h.netherCoords.get());
            int maxW = 0;
            for (String line : lines) {
                maxW = Math.max(maxW, mc.textRenderer.getWidth(line));
            }
            return maxW + 12;
        }

        @Override
        public int getHeight(MinecraftClient mc, NeonClient client) {
            HudModule h = hud(client);
            List<String> lines = getCoordLines(mc, h != null && h.netherCoords.get());
            return lines.size() * 11 + 6;
        }

        @Override
        public boolean isVisible(MinecraftClient mc, NeonClient client) {
            HudModule h = hud(client);
            return h != null && h.isEnabled() && h.coordinates.get();
        }

        @Override
        public boolean isEditable(MinecraftClient mc, NeonClient client) {
            HudModule h = hud(client);
            return h != null && h.coordinates.get();
        }

        @Override
        public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) {
            HudModule h = hud(client);
            if (h == null) return;
            List<String> lines = getCoordLines(mc, h.netherCoords.get());
            int x = h.coordsX.getInt();
            int y = h.coordsY.getInt();
            int maxW = 0;
            for (String line : lines) {
                maxW = Math.max(maxW, mc.textRenderer.getWidth(line));
            }
            int w = maxW + 12;
            int height = lines.size() * 11 + 6;
            RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, height, h.accentColor.get(), false);
            for (int i = 0; i < lines.size(); i++) {
                int color = i == 0 ? TEXT_COLOR : SUB_TEXT_COLOR;
                ctx.drawTextWithShadow(mc.textRenderer, lines.get(i), x + 6, y + 4 + i * 11, color);
            }
        }
    }

    private static final class StatsElement implements HudElement {
        @Override
        public String getId() {
            return "stats";
        }

        @Override
        public String getDisplayName() {
            return "FPS / TPS / Ping";
        }

        @Override
        public int getX(MinecraftClient mc) {
            HudModule h = hud(NeonClient.getInstance());
            return h != null ? h.statsX.getInt() : 6;
        }

        @Override
        public int getY(MinecraftClient mc) {
            HudModule h = hud(NeonClient.getInstance());
            return h != null ? h.statsY.getInt() : 60;
        }

        @Override
        public void setPosition(int x, int y) {
            HudModule h = hud(NeonClient.getInstance());
            if (h != null) {
                h.statsX.set((double) x);
                h.statsY.set((double) y);
            }
        }

        @Override
        public int getWidth(MinecraftClient mc, NeonClient client) {
            HudModule h = hud(client);
            if (h == null) return 60;
            String text = getStatsText(mc, client.getTpsTracker(), h.fps.get(), h.tpsAndPing.get());
            return Math.max(40, mc.textRenderer.getWidth(text) + 12);
        }

        @Override
        public int getHeight(MinecraftClient mc, NeonClient client) {
            return 16;
        }

        @Override
        public boolean isVisible(MinecraftClient mc, NeonClient client) {
            HudModule h = hud(client);
            return h != null && h.isEnabled() && (h.fps.get() || h.tpsAndPing.get());
        }

        @Override
        public boolean isEditable(MinecraftClient mc, NeonClient client) {
            HudModule h = hud(client);
            return h != null && (h.fps.get() || h.tpsAndPing.get());
        }

        @Override
        public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) {
            HudModule h = hud(client);
            if (h == null) return;
            String stats = getStatsText(mc, client.getTpsTracker(), h.fps.get(), h.tpsAndPing.get());
            if (stats.isEmpty()) return;
            int x = h.statsX.getInt();
            int y = h.statsY.getInt();
            int w = mc.textRenderer.getWidth(stats) + 12;
            RenderUtils.drawLiquidGlassAccent(ctx, x, y, w, 16, h.accentColor.get(), false);
            ctx.drawTextWithShadow(mc.textRenderer, stats, x + 6, y + 4, TEXT_COLOR);
        }
    }

    private static final class TargetHudElement implements HudElement {
        private static TargetHudModule mod(NeonClient client) {
            return client != null ? client.getModuleManager().get(TargetHudModule.class) : null;
        }

        @Override
        public String getId() {
            return "target_hud";
        }

        @Override
        public String getDisplayName() {
            return "TargetHUD";
        }

        @Override
        public int getX(MinecraftClient mc) {
            TargetHudModule m = mod(NeonClient.getInstance());
            return m != null ? m.resolveX(mc) : mc.getWindow().getScaledWidth() / 2 + 16;
        }

        @Override
        public int getY(MinecraftClient mc) {
            TargetHudModule m = mod(NeonClient.getInstance());
            return m != null ? m.resolveY(mc) : mc.getWindow().getScaledHeight() / 2 + 16;
        }

        @Override
        public void setPosition(int x, int y) {
            TargetHudModule m = mod(NeonClient.getInstance());
            if (m != null) {
                m.hudX.set((double) x);
                m.hudY.set((double) y);
            }
        }

        @Override
        public int getWidth(MinecraftClient mc, NeonClient client) {
            return TargetHudModule.CARD_WIDTH;
        }

        @Override
        public int getHeight(MinecraftClient mc, NeonClient client) {
            return TargetHudModule.CARD_HEIGHT;
        }

        @Override
        public boolean isVisible(MinecraftClient mc, NeonClient client) {
            TargetHudModule m = mod(client);
            return m != null && m.isEnabled() && m.hasActiveTarget(mc);
        }

        @Override
        public boolean isEditable(MinecraftClient mc, NeonClient client) {
            TargetHudModule m = mod(client);
            return m != null && m.isEnabled();
        }

        @Override
        public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) {
            TargetHudModule m = mod(client);
            if (m != null) {
                m.renderCard(ctx, mc, client, preview);
            }
        }
    }

    private static final class ArmorHudElement implements HudElement {
        private static ArmorHudModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(ArmorHudModule.class) : null; }
        @Override public String getId() { return "armor_hud"; }
        @Override public String getDisplayName() { return "Armor HUD"; }
        @Override public int getX(MinecraftClient mc) { ArmorHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 6; }
        @Override public int getY(MinecraftClient mc) { ArmorHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 6; }
        @Override public void setPosition(int x, int y) { ArmorHudModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { ArmorHudModule m = mod(client); return m != null ? m.getWidgetWidth() : 104; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { ArmorHudModule m = mod(client); return m != null ? m.getWidgetHeight() : 34; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { ArmorHudModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { ArmorHudModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }

    private static final class PotionHudElement implements HudElement {
        private static PotionHudModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(PotionHudModule.class) : null; }
        @Override public String getId() { return "potion_hud"; }
        @Override public String getDisplayName() { return "Potion HUD"; }
        @Override public int getX(MinecraftClient mc) { PotionHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 6; }
        @Override public int getY(MinecraftClient mc) { PotionHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 84; }
        @Override public void setPosition(int x, int y) { PotionHudModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { PotionHudModule m = mod(client); return m != null ? m.getWidgetWidth(mc, true) : 94; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { PotionHudModule m = mod(client); return m != null ? m.getWidgetHeight(mc, true) : 30; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { PotionHudModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { PotionHudModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }

    private static final class ItemCounterHudElement implements HudElement {
        private static ItemCounterHudModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(ItemCounterHudModule.class) : null; }
        @Override public String getId() { return "item_counter_hud"; }
        @Override public String getDisplayName() { return "Item Counter HUD"; }
        @Override public int getX(MinecraftClient mc) { ItemCounterHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 6; }
        @Override public int getY(MinecraftClient mc) { ItemCounterHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 110; }
        @Override public void setPosition(int x, int y) { ItemCounterHudModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { ItemCounterHudModule m = mod(client); return m != null ? m.getWidgetWidth() : 110; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { ItemCounterHudModule m = mod(client); return m != null ? m.getWidgetHeight() : 22; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { ItemCounterHudModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { ItemCounterHudModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }

    private static final class CombatStatsHudElement implements HudElement {
        private static CombatStatsHudModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(CombatStatsHudModule.class) : null; }
        @Override public String getId() { return "combat_stats_hud"; }
        @Override public String getDisplayName() { return "CPS / Combo HUD"; }
        @Override public int getX(MinecraftClient mc) { CombatStatsHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 6; }
        @Override public int getY(MinecraftClient mc) { CombatStatsHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 132; }
        @Override public void setPosition(int x, int y) { CombatStatsHudModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { CombatStatsHudModule m = mod(client); return m != null ? m.getWidgetWidth(mc, true) : 120; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { CombatStatsHudModule m = mod(client); return m != null ? m.getWidgetHeight() : 16; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { CombatStatsHudModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { CombatStatsHudModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }

    private static final class MaceHudElement implements HudElement {
        private static MaceHudModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(MaceHudModule.class) : null; }
        @Override public String getId() { return "mace_hud"; }
        @Override public String getDisplayName() { return "Mace HUD"; }
        @Override public int getX(MinecraftClient mc) { MaceHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 6; }
        @Override public int getY(MinecraftClient mc) { MaceHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 154; }
        @Override public void setPosition(int x, int y) { MaceHudModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { MaceHudModule m = mod(client); return m != null ? m.getWidgetWidth(mc, true) : 130; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { MaceHudModule m = mod(client); return m != null ? m.getWidgetHeight() : 16; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { MaceHudModule m = mod(client); return m != null && m.isEnabled() && m.shouldRenderLive(mc); }
        @Override public boolean isEditable(MinecraftClient mc, NeonClient client) { MaceHudModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { MaceHudModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }

    private static final class RadarHudElement implements HudElement {
        private static RadarHudModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(RadarHudModule.class) : null; }
        @Override public String getId() { return "radar_hud"; }
        @Override public String getDisplayName() { return "Radar HUD"; }
        @Override public int getX(MinecraftClient mc) { RadarHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 6; }
        @Override public int getY(MinecraftClient mc) { RadarHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 6; }
        @Override public void setPosition(int x, int y) { RadarHudModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { RadarHudModule m = mod(client); return m != null ? m.getWidgetSize() : 88; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { RadarHudModule m = mod(client); return m != null ? m.getWidgetSize() : 88; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { RadarHudModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { RadarHudModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }

    private static final class DurabilityAlertElement implements HudElement {
        private static DurabilityAlertModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(DurabilityAlertModule.class) : null; }
        @Override public String getId() { return "durability_alert"; }
        @Override public String getDisplayName() { return "Durability Alert"; }
        @Override public int getX(MinecraftClient mc) { DurabilityAlertModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 10; }
        @Override public int getY(MinecraftClient mc) { DurabilityAlertModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 200; }
        @Override public void setPosition(int x, int y) { DurabilityAlertModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { DurabilityAlertModule m = mod(client); return m != null ? m.getWidgetWidth(mc, true) : 120; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { DurabilityAlertModule m = mod(client); return m != null ? m.getWidgetHeight(mc, true) : 20; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { DurabilityAlertModule m = mod(client); return m != null && m.isEnabled() && m.hasLowItems(mc); }
        @Override public boolean isEditable(MinecraftClient mc, NeonClient client) { DurabilityAlertModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { DurabilityAlertModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }

    private static final class PaperDollElement implements HudElement {
        private static PaperDollModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(PaperDollModule.class) : null; }
        @Override public String getId() { return "paper_doll"; }
        @Override public String getDisplayName() { return "Paper Doll"; }
        @Override public int getX(MinecraftClient mc) { PaperDollModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 8; }
        @Override public int getY(MinecraftClient mc) { PaperDollModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 150; }
        @Override public void setPosition(int x, int y) { PaperDollModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { PaperDollModule m = mod(client); return m != null ? m.getWidgetWidth() : 50; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { PaperDollModule m = mod(client); return m != null ? m.getWidgetHeight() : 72; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { PaperDollModule m = mod(client); return m != null && m.isEnabled() && m.shouldRenderLive(mc); }
        @Override public boolean isEditable(MinecraftClient mc, NeonClient client) { PaperDollModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { PaperDollModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }

    private static final class BiomeClockHudElement implements HudElement {
        private static BiomeClockHudModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(BiomeClockHudModule.class) : null; }
        @Override public String getId() { return "biome_clock_hud"; }
        @Override public String getDisplayName() { return "Biome & Clock HUD"; }
        @Override public int getX(MinecraftClient mc) { BiomeClockHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 6; }
        @Override public int getY(MinecraftClient mc) { BiomeClockHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 62; }
        @Override public void setPosition(int x, int y) { BiomeClockHudModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { BiomeClockHudModule m = mod(client); return m != null ? m.getWidgetWidth(mc, true) : 140; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { BiomeClockHudModule m = mod(client); return m != null ? m.getWidgetHeight() : 16; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { BiomeClockHudModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { BiomeClockHudModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }

    private static final class KeystrokesHudElement implements HudElement {
        private static KeystrokesHudModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(KeystrokesHudModule.class) : null; }
        @Override public String getId() { return "keystrokes_hud"; }
        @Override public String getDisplayName() { return "Keystrokes HUD"; }
        @Override public int getX(MinecraftClient mc) { KeystrokesHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 6; }
        @Override public int getY(MinecraftClient mc) { KeystrokesHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 230; }
        @Override public void setPosition(int x, int y) { KeystrokesHudModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { KeystrokesHudModule m = mod(client); return m != null ? m.getWidgetWidth() : 64; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { KeystrokesHudModule m = mod(client); return m != null ? m.getWidgetHeight() : 76; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { KeystrokesHudModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { KeystrokesHudModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }

    private static final class DirectionHudElement implements HudElement {
        private static DirectionHudModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(DirectionHudModule.class) : null; }
        @Override public String getId() { return "direction_hud"; }
        @Override public String getDisplayName() { return "Direction Compass"; }
        @Override public int getX(MinecraftClient mc) { DirectionHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 120; }
        @Override public int getY(MinecraftClient mc) { DirectionHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 6; }
        @Override public void setPosition(int x, int y) { DirectionHudModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { DirectionHudModule m = mod(client); return m != null ? m.getWidgetWidth() : 132; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { DirectionHudModule m = mod(client); return m != null ? m.getWidgetHeight() : 20; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { DirectionHudModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { DirectionHudModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }

    private static final class SpeedometerHudElement implements HudElement {
        private static SpeedometerHudModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(SpeedometerHudModule.class) : null; }
        @Override public String getId() { return "speedometer_hud"; }
        @Override public String getDisplayName() { return "Speedometer HUD"; }
        @Override public int getX(MinecraftClient mc) { SpeedometerHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 6; }
        @Override public int getY(MinecraftClient mc) { SpeedometerHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 174; }
        @Override public void setPosition(int x, int y) { SpeedometerHudModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { SpeedometerHudModule m = mod(client); return m != null ? m.getWidgetWidth(mc, true) : 140; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { SpeedometerHudModule m = mod(client); return m != null ? m.getWidgetHeight() : 16; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { SpeedometerHudModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { SpeedometerHudModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }

    private static final class SaturationHudElement implements HudElement {
        private static SaturationHudModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(SaturationHudModule.class) : null; }
        @Override public String getId() { return "saturation_hud"; }
        @Override public String getDisplayName() { return "Saturation HUD"; }
        @Override public int getX(MinecraftClient mc) { SaturationHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 200; }
        @Override public int getY(MinecraftClient mc) { SaturationHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 200; }
        @Override public void setPosition(int x, int y) { SaturationHudModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { SaturationHudModule m = mod(client); return m != null ? m.getWidgetWidth() : 126; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { SaturationHudModule m = mod(client); return m != null ? m.getWidgetHeight() : 22; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { SaturationHudModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { SaturationHudModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }

    private static final class HorseStatsHudElement implements HudElement {
        private static HorseStatsHudModule mod(NeonClient c) { return c != null ? c.getModuleManager().get(HorseStatsHudModule.class) : null; }
        @Override public String getId() { return "horse_stats_hud"; }
        @Override public String getDisplayName() { return "Horse Stats HUD"; }
        @Override public int getX(MinecraftClient mc) { HorseStatsHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveX(mc) : 120; }
        @Override public int getY(MinecraftClient mc) { HorseStatsHudModule m = mod(NeonClient.getInstance()); return m != null ? m.resolveY(mc) : 220; }
        @Override public void setPosition(int x, int y) { HorseStatsHudModule m = mod(NeonClient.getInstance()); if (m != null) { m.hudX.set((double) x); m.hudY.set((double) y); } }
        @Override public int getWidth(MinecraftClient mc, NeonClient client) { HorseStatsHudModule m = mod(client); return m != null ? m.getWidgetWidth() : 164; }
        @Override public int getHeight(MinecraftClient mc, NeonClient client) { HorseStatsHudModule m = mod(client); return m != null ? m.getWidgetHeight() : 26; }
        @Override public boolean isVisible(MinecraftClient mc, NeonClient client) { HorseStatsHudModule m = mod(client); return m != null && m.isEnabled() && m.shouldRenderLive(mc); }
        @Override public boolean isEditable(MinecraftClient mc, NeonClient client) { HorseStatsHudModule m = mod(client); return m != null && m.isEnabled(); }
        @Override public void render(DrawContext ctx, MinecraftClient mc, NeonClient client, boolean preview) { HorseStatsHudModule m = mod(client); if (m != null) m.renderWidget(ctx, mc, client, preview); }
    }
}
