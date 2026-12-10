package com.neonclient.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.util.Util;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Small helpers for drawing world-space things (boxes, labels, lines) on the 2D overlay. */
public final class WorldDraw {
    private static final java.util.List<int[]> TAKEN = new java.util.ArrayList<>();
    private static long lastTagNs;

    private WorldDraw() {
    }

    /** Opacity for something at this distance: crisp when close, faint (never invisible) when far. */
    public static int fadeAlpha(double dist) {
        double t = Math.max(0.0, Math.min(1.0, (dist - 24.0) / 140.0));
        return (int) Math.round(255.0 - t * 150.0);
    }

    /**
     * Clean floating tag: small dark pill with a colored accent bar, fading with distance. Tags that would sit on
     * top of each other are pushed upwards instead, so close groups stay readable.
     */
    public static void tag(DrawContext ctx, MinecraftClient mc, double x, double y, double z, String text, int color, double dist) {
        ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectToScreen(x, y, z, width(mc), height(mc));
        if (pt == null) {
            return;
        }
        long now = Util.getMeasuringTimeNano();
        if (now - lastTagNs > 6_000_000L) {
            TAKEN.clear(); // a new frame started
        }
        lastTagNs = now;
        float s = 0.8f;
        int tw = mc.textRenderer.getWidth(text);
        int w = Math.round((tw + 10) * s);
        int h = Math.round(12 * s) + 2;
        int bx = Math.round(pt.x()) - w / 2;
        int by = Math.round(pt.y()) - h;
        for (int guard = 0; guard < 12; guard++) {
            boolean hit = false;
            for (int[] r : TAKEN) {
                if (bx < r[2] && bx + w > r[0] && by < r[3] && by + h > r[1]) {
                    by = r[1] - h - 1;
                    hit = true;
                    break;
                }
            }
            if (!hit) {
                break;
            }
        }
        TAKEN.add(new int[]{bx, by, bx + w, by + h});
        int a = fadeAlpha(dist);
        int bg = ((Math.min(200, a) * 7 / 10) << 24) | 0x0A0E14;
        ctx.fill(bx, by, bx + w, by + h, bg);
        ctx.fill(bx, by, bx + 2, by + h, alpha(color, a));
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(bx + 5 * s, by + 2.0f);
        m.scale(s, s);
        ctx.drawTextWithShadow(mc.textRenderer, text, 0, 0, alpha(color, Math.max(150, a)));
        m.popMatrix();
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
        int w = width(mc);
        int h = height(mc);
        ProjectionUtils.ScreenPoint c = ProjectionUtils.projectToScreen(
                (b.minX + b.maxX) * 0.5, (b.minY + b.maxY) * 0.5, (b.minZ + b.maxZ) * 0.5, w, h);
        if (c == null) {
            return;
        }
        double hx = (b.maxX - b.minX) * 0.5;
        double hy = (b.maxY - b.minY) * 0.5;
        double cx = (b.minX + b.maxX) * 0.5;
        double cy = (b.minY + b.maxY) * 0.5;
        double cz = (b.minZ + b.maxZ) * 0.5;
        ProjectionUtils.ScreenPoint e = ProjectionUtils.projectToScreen(cx, cy + hy, cz, w, h);
        float px = e == null ? 99f : Math.abs(e.y() - c.y()) * 2f;
        if (px < 7f) {
            // too small for a readable wireframe: small filled marker instead
            int x = Math.round(c.x());
            int y = Math.round(c.y());
            int r = 2;
            ctx.fill(x - r - 1, y - r - 1, x + r + 2, y + r + 2, 0x90000000);
            ctx.fill(x - r, y - r, x + r + 1, y + r + 1, color);
            return;
        }
        RenderUtils.drawProjectedBox(ctx, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, w, h, color);
    }

    /** Tracer line that starts a bit away from the crosshair so lines do not pile up in the middle. */
    public static void line(DrawContext ctx, float cx, float cy, float px, float py, int color) {
        float dx = px - cx;
        float dy = py - cy;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 40f) {
            return;
        }
        float k = 22f / len;
        RenderUtils.drawLine(ctx, cx + dx * k, cy + dy * k, px, py, color);
    }

    /** Line from the screen center / bottom to a world point; points off screen are clamped to the edge. */
    public static void tracer(DrawContext ctx, MinecraftClient mc, boolean fromBottom, double x, double y, double z, int color) {
        int w = width(mc);
        int h = height(mc);
        ProjectionUtils.ScreenPoint pt = ProjectionUtils.projectClamped(x, y, z, w, h, 4, 4, 4);
        if (pt != null) {
            if (fromBottom) {
                RenderUtils.drawLine(ctx, w * 0.5f, h, pt.x(), pt.y(), color);
            } else {
                line(ctx, w * 0.5f, h * 0.5f, pt.x(), pt.y(), color);
            }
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
