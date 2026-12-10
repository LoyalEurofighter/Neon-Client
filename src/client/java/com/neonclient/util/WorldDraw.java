package com.neonclient.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Small helpers for drawing world-space things (boxes, labels, lines) on the 2D overlay. */
public final class WorldDraw {
    private WorldDraw() {
    }

    public static int width(MinecraftClient mc) {
        return mc.getWindow().getScaledWidth();
    }

    public static int height(MinecraftClient mc) {
        return mc.getWindow().getScaledHeight();
    }

    /** Entity bounding box at the interpolated (smooth) position. */
    public static Box lerpedBox(Entity e, float tickDelta) {
        Vec3d p = e.getLerpedPos(tickDelta);
        double hw = e.getWidth() / 2.0;
        return new Box(p.x - hw, p.y, p.z - hw, p.x + hw, p.y + e.getHeight(), p.z + hw);
    }

    public static void box(DrawContext ctx, MinecraftClient mc, Box b, int color) {
        RenderUtils.drawProjectedBox(ctx, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, width(mc), height(mc), color);
    }

    /** Line from the screen center / bottom to a world point; points off screen are clamped to the edge. */
    public static void tracer(DrawContext ctx, MinecraftClient mc, boolean fromBottom, double x, double y, double z, int color) {
        int w = width(mc);
        int h = height(mc);
        ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectClamped(x, y, z, w, h, 4, 4, 4);
        if (pt != null) {
            RenderUtils.drawLine(ctx, w * 0.5f, fromBottom ? h : h * 0.5f, pt.x(), pt.y(), color);
        }
    }

    /** Dark pill with text, centered on the point. */
    public static void label(DrawContext ctx, MinecraftClient mc, double x, double y, double z, String text, int color) {
        ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectToScreen(x, y, z, width(mc), height(mc));
        if (pt == null) {
            return;
        }
        int tw = mc.textRenderer.getWidth(text);
        int bx = Math.round(pt.x()) - tw / 2 - 3;
        int by = Math.round(pt.y()) - 12;
        ctx.fill(bx, by, bx + tw + 6, by + 12, 0xB00A0E14);
        ctx.drawTextWithShadow(mc.textRenderer, text, bx + 3, by + 2, color | 0xFF000000);
    }

    public static int alpha(int rgb, int a) {
        return (rgb & 0x00FFFFFF) | (a << 24);
    }
}
