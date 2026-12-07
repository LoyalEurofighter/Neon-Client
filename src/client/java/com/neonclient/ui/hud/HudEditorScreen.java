package com.neonclient.ui.hud;

import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.HudModule;
import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.List;

/**
 * Simple drag-and-drop HUD Editor screen for repositioning HUD elements.
 */
public class HudEditorScreen extends Screen {
    private enum DragTarget {
        NONE,
        WATERMARK,
        COORDS,
        STATS
    }

    private final Screen parent;
    private DragTarget dragging = DragTarget.NONE;
    private double dragOffsetX;
    private double dragOffsetY;

    public HudEditorScreen(Screen parent) {
        super(Text.literal("Neon HUD Editor"));
        this.parent = parent;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0x55000000);

        NeonClient client = NeonClient.getInstance();
        MinecraftClient mc = this.client;
        if (client == null || mc == null) {
            return;
        }
        HudModule hud = client.getModuleManager().get(HudModule.class);
        if (hud == null) {
            return;
        }

        // Render live HUD preview + interactive outlines
        client.getHudRenderer().renderAll(ctx, mc, client, hud);

        int highlight = 0xFF00E5FF;
        if (hud.watermark.get()) {
            int[] box = getWatermarkBox(mc, client, hud);
            RenderUtils.drawBorder(ctx, box[0] - 1, box[1] - 1, box[2] + 2, box[3] + 2, highlight);
        }
        if (hud.coordinates.get()) {
            int[] box = getCoordsBox(mc, hud);
            RenderUtils.drawBorder(ctx, box[0] - 1, box[1] - 1, box[2] + 2, box[3] + 2, highlight);
        }
        if (hud.fps.get() || hud.tpsAndPing.get()) {
            int[] box = getStatsBox(mc, client, hud);
            RenderUtils.drawBorder(ctx, box[0] - 1, box[1] - 1, box[2] + 2, box[3] + 2, highlight);
        }

        String hint = "HUD Editor: Drag elements to reposition | Press ESC to save & return";
        int hintW = this.textRenderer.getWidth(hint);
        ctx.fill((this.width - hintW) / 2 - 6, this.height - 24, (this.width + hintW) / 2 + 6, this.height - 8, 0xCC10141C);
        ctx.drawTextWithShadow(this.textRenderer, hint, (this.width - hintW) / 2, this.height - 20, 0xFFE8F1F8);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() != 0 || this.client == null) {
            return super.mouseClicked(click, doubled);
        }
        NeonClient neon = NeonClient.getInstance();
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        if (hud == null) {
            return false;
        }

        double mx = click.x();
        double my = click.y();

        if (hud.watermark.get()) {
            int[] b = getWatermarkBox(this.client, neon, hud);
            if (RenderUtils.isHovered(mx, my, b[0], b[1], b[2], b[3])) {
                dragging = DragTarget.WATERMARK;
                dragOffsetX = mx - b[0];
                dragOffsetY = my - b[1];
                return true;
            }
        }
        if (hud.coordinates.get()) {
            int[] b = getCoordsBox(this.client, hud);
            if (RenderUtils.isHovered(mx, my, b[0], b[1], b[2], b[3])) {
                dragging = DragTarget.COORDS;
                dragOffsetX = mx - b[0];
                dragOffsetY = my - b[1];
                return true;
            }
        }
        if (hud.fps.get() || hud.tpsAndPing.get()) {
            int[] b = getStatsBox(this.client, neon, hud);
            if (RenderUtils.isHovered(mx, my, b[0], b[1], b[2], b[3])) {
                dragging = DragTarget.STATS;
                dragOffsetX = mx - b[0];
                dragOffsetY = my - b[1];
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (dragging == DragTarget.NONE) {
            return super.mouseDragged(click, deltaX, deltaY);
        }
        NeonClient neon = NeonClient.getInstance();
        HudModule hud = neon != null ? neon.getModuleManager().get(HudModule.class) : null;
        if (hud == null) {
            return false;
        }

        double newX = Math.max(2, Math.min(this.width - 40, click.x() - dragOffsetX));
        double newY = Math.max(2, Math.min(this.height - 20, click.y() - dragOffsetY));

        switch (dragging) {
            case WATERMARK -> {
                hud.watermarkX.set(newX);
                hud.watermarkY.set(newY);
            }
            case COORDS -> {
                hud.coordsX.set(newX);
                hud.coordsY.set(newY);
            }
            case STATS -> {
                hud.statsX.set(newX);
                hud.statsY.set(newY);
            }
            default -> {
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (dragging != DragTarget.NONE) {
            dragging = DragTarget.NONE;
            NeonClient neon = NeonClient.getInstance();
            if (neon != null) {
                neon.getConfigManager().scheduleSave();
            }
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public void close() {
        NeonClient neon = NeonClient.getInstance();
        if (neon != null) {
            neon.getConfigManager().save();
        }
        if (this.client != null) {
            this.client.setScreen(parent);
        }
    }

    private int[] getWatermarkBox(MinecraftClient mc, NeonClient neon, HudModule hud) {
        int w = 14 + mc.textRenderer.getWidth(HudRenderer.getWatermarkText(neon)) + 14;
        return new int[]{hud.watermarkX.getInt(), hud.watermarkY.getInt(), w, 19};
    }

    private int[] getCoordsBox(MinecraftClient mc, HudModule hud) {
        List<String> lines = HudRenderer.getCoordLines(mc, hud.netherCoords.get());
        int maxW = 0;
        for (String line : lines) {
            maxW = Math.max(maxW, mc.textRenderer.getWidth(line));
        }
        return new int[]{hud.coordsX.getInt(), hud.coordsY.getInt(), maxW + 12, lines.size() * 11 + 6};
    }

    private int[] getStatsBox(MinecraftClient mc, NeonClient neon, HudModule hud) {
        String text = HudRenderer.getStatsText(mc, neon.getTpsTracker(), hud.fps.get(), hud.tpsAndPing.get());
        int w = Math.max(40, mc.textRenderer.getWidth(text) + 12);
        return new int[]{hud.statsX.getInt(), hud.statsY.getInt(), w, 16};
    }
}
