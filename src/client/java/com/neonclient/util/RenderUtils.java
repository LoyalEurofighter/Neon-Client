package com.neonclient.util;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;

/**
 * High-performance 2D {@link DrawContext} rendering helpers:
 * <ul>
 *   <li>GPU-rotated single-quad straight lines (smooth, non-pixelated, zero per-pixel lag)</li>
 *   <li>Optimized rounded-corner Liquid Glass panels & full-pill UI buttons</li>
 *   <li>Universal minimalist backdrop + top-right Periodic Table Neon ({@code 10 Ne}) element badge</li>
 *   <li>3D-projected wireframe block boxes</li>
 * </ul>
 */
public final class RenderUtils {
    public static final Identifier LOGO_TEXTURE = Identifier.of("neon-client", "icon.png");
    public static final Identifier BACKDROP_TEXTURE = Identifier.of("neon-client", "textures/gui/backdrop.png");
    private static final float BACKDROP_ASPECT = 16.0f / 9.0f;

    private static final int[][] BOX_EDGES = {
            {0, 1}, {1, 2}, {2, 3}, {3, 0},
            {4, 5}, {5, 6}, {6, 7}, {7, 4},
            {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };

    private RenderUtils() {
    }

    public static void drawBorder(DrawContext ctx, int x, int y, int width, int height, int color) {
        if (width <= 0 || height <= 0) return;
        int x2 = x + width - 1;
        int y2 = y + height - 1;
        ctx.drawHorizontalLine(x, x2, y, color);
        ctx.drawHorizontalLine(x, x2, y2, color);
        ctx.drawVerticalLine(x, y, y2, color);
        ctx.drawVerticalLine(x2, y, y2, color);
    }

    public static void drawBox(DrawContext ctx, int x, int y, int width, int height, int fillColor, int borderColor) {
        ctx.fill(x, y, x + width, y + height, fillColor);
        drawBorder(ctx, x, y, width, height, borderColor);
    }

    private static int cornerInset(int dy, int radius) {
        if (radius <= 0 || dy >= radius) return 0;
        double dist = radius - dy - 0.5;
        double dx = radius - Math.sqrt(Math.max(0.0, radius * radius - dist * dist));
        return (int) Math.floor(dx);
    }

    public static void fillRoundedRect(DrawContext ctx, int x, int y, int width, int height, int radius, int color) {
        if (width <= 0 || height <= 0) return;
        int r = Math.min(radius, Math.min(width / 2, height / 2));
        if (r <= 0) {
            ctx.fill(x, y, x + width, y + height, color);
            return;
        }
        for (int dy = 0; dy < r; dy++) {
            int inset = cornerInset(dy, r);
            ctx.fill(x + inset, y + dy, x + width - inset, y + dy + 1, color);
            int by = y + height - 1 - dy;
            if (by > y + dy) {
                ctx.fill(x + inset, by, x + width - inset, by + 1, color);
            }
        }
        if (height > r * 2) {
            ctx.fill(x, y + r, x + width, y + height - r, color);
        }
    }

    /**
     * Fast rounded vertical gradient: uses ONE {@code ctx.fillGradient} for the middle body
     * and only draws {@code r} thin corner rows at top & bottom.
     */
    public static void fillRoundedGradient(DrawContext ctx, int x, int y, int width, int height, int radius, int topColor, int bottomColor) {
        if (width <= 0 || height <= 0) return;
        int r = Math.min(radius, Math.min(width / 2, height / 2));
        if (r <= 0) {
            ctx.fillGradient(x, y, x + width, y + height, topColor, bottomColor);
            return;
        }
        float invH = height <= 1 ? 0.0f : 1.0f / (float) (height - 1);
        for (int dy = 0; dy < r; dy++) {
            int inset = cornerInset(dy, r);
            int topC = lerpArgb(topColor, bottomColor, dy * invH);
            ctx.fill(x + inset, y + dy, x + width - inset, y + dy + 1, topC);
            int by = y + height - 1 - dy;
            if (by > y + dy) {
                int botC = lerpArgb(topColor, bottomColor, (height - 1 - dy) * invH);
                ctx.fill(x + inset, by, x + width - inset, by + 1, botC);
            }
        }
        if (height > r * 2) {
            int midTopC = lerpArgb(topColor, bottomColor, r * invH);
            int midBotC = lerpArgb(topColor, bottomColor, (height - 1 - r) * invH);
            ctx.fillGradient(x, y + r, x + width, y + height - r, midTopC, midBotC);
        }
    }

    public static void drawRoundedRim(DrawContext ctx, int x, int y, int width, int height, int radius, int topColor, int sideColor, int bottomColor) {
        if (width <= 2 || height <= 2) return;
        int r = Math.min(radius, Math.min(width / 2, height / 2));

        int topInset = cornerInset(0, r);
        ctx.fill(x + topInset, y, x + width - topInset, y + 1, topColor);
        ctx.fill(x + topInset, y + height - 1, x + width - topInset, y + height, bottomColor);

        for (int dy = 1; dy < r; dy++) {
            int inset = cornerInset(dy, r);
            int prevInset = cornerInset(dy - 1, r);
            int span = Math.max(1, prevInset - inset);
            ctx.fill(x + inset, y + dy, x + inset + span, y + dy + 1, topColor);
            ctx.fill(x + width - inset - span, y + dy, x + width - inset, y + dy + 1, topColor);
            int by = y + height - 1 - dy;
            ctx.fill(x + inset, by, x + inset + span, by + 1, bottomColor);
            ctx.fill(x + width - inset - span, by, x + width - inset, by + 1, bottomColor);
        }

        if (height > r * 2) {
            ctx.fill(x, y + r, x + 1, y + height - r, sideColor);
            ctx.fill(x + width - 1, y + r, x + width, y + height - r, sideColor);
        }
    }

    public static void drawLiquidGlass(DrawContext ctx, int x, int y, int width, int height, int accentColor) {
        if (width <= 4 || height <= 4) return;
        int radius = Math.min(7, Math.min(width / 3, height / 3));

        fillRoundedRect(ctx, x + 1, y + 2, width, height, radius, 0x3E000000);
        fillRoundedGradient(ctx, x, y, width, height, radius, 0x72181E2C, 0x8E0A0D16);

        int sheenH = Math.max(3, height / 2);
        fillRoundedGradient(ctx, x + 1, y + 1, width - 2, sheenH, Math.max(1, radius - 1), 0x3AFFFFFF, 0x04FFFFFF);

        int glowStart = y + height / 2;
        int glowH = height - (height / 2) - 1;
        if (glowH > 1) {
            int bottomGlow = (accentColor & 0x00FFFFFF) | 0x2E000000;
            fillRoundedGradient(ctx, x + 1, glowStart, width - 2, glowH, Math.max(1, radius - 1), 0x00000000, bottomGlow);
        }

        drawRoundedRim(ctx, x, y, width, height, radius, 0x80FFFFFF, 0x3AFFFFFF, 0x52000000);
    }

    public static void drawLiquidGlassAccent(
            DrawContext ctx,
            int x,
            int y,
            int width,
            int height,
            int accentColor,
            boolean accentOnRight
    ) {
        drawLiquidGlass(ctx, x, y, width, height, accentColor);
        int barY = y + Math.min(3, height / 4);
        int barH = Math.max(2, height - Math.min(6, height / 2));
        if (accentOnRight) {
            ctx.fill(x + width - 3, barY, x + width - 1, barY + barH, accentColor);
        } else {
            ctx.fill(x + 1, barY, x + 3, barY + barH, accentColor);
        }
    }

    /**
     * Full-pill capsule Liquid Glass button for Minecraft UI menus only.
     */
    public static void drawLiquidGlassButton(
            DrawContext ctx,
            int x,
            int y,
            int width,
            int height,
            boolean active,
            boolean hovered,
            int accentColor
    ) {
        int radius = Math.max(2, Math.min(height / 2, width / 2));

        fillRoundedRect(ctx, x, y + 2, width, height, radius, 0x2A000000);

        int topFill = !active ? 0x26080A0F : (hovered ? 0x4C1D2432 : 0x2A0E121A);
        int bottomFill = !active ? 0x3406080C : (hovered ? 0x5E121824 : 0x420A0D14);
        fillRoundedGradient(ctx, x, y, width, height, radius, topFill, bottomFill);

        int innerR = Math.max(1, radius - 1);
        int sheenH = Math.max(3, height / 2);
        int sheenTop = !active ? 0x10FFFFFF : (hovered ? 0x46FFFFFF : 0x30FFFFFF);
        fillRoundedGradient(ctx, x + 1, y + 1, width - 2, sheenH, innerR, sheenTop, 0x04FFFFFF);

        int bounceH = Math.max(2, height / 3);
        int bounceBottom = !active ? 0x06FFFFFF : (hovered ? 0x28FFFFFF : 0x18FFFFFF);
        fillRoundedGradient(ctx, x + 1, y + height - bounceH - 1, width - 2, bounceH, innerR, 0x00FFFFFF, bounceBottom);

        int topRim = !active ? 0x38FFFFFF : (hovered ? 0xDCFFFFFF : 0x98FFFFFF);
        int sideRim = !active ? 0x28FFFFFF : (hovered ? 0xB8FFFFFF : 0x74FFFFFF);
        int bottomRim = !active ? 0x28FFFFFF : (hovered ? 0xA8FFFFFF : 0x6CFFFFFF);
        drawRoundedRim(ctx, x, y, width, height, radius, topRim, sideRim, bottomRim);
    }

    /**
     * Draws the universal minimalist 16:9 backdrop cover-fit across any screen size.
     */
    public static void drawBackdrop(DrawContext ctx, int screenWidth, int screenHeight) {
        if (screenWidth <= 0 || screenHeight <= 0) return;
        float screenAspect = (float) screenWidth / (float) screenHeight;
        int drawW;
        int drawH;
        if (screenAspect > BACKDROP_ASPECT) {
            drawW = screenWidth;
            drawH = Math.round(screenWidth / BACKDROP_ASPECT);
        } else {
            drawH = screenHeight;
            drawW = Math.round(screenHeight * BACKDROP_ASPECT);
        }
        int drawX = (screenWidth - drawW) / 2;
        int drawY = (screenHeight - drawH) / 2;
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, BACKDROP_TEXTURE, drawX, drawY, 0.0f, 0.0f, drawW, drawH, drawW, drawH);
    }

    /**
     * Draws a Periodic Table element tile for Neon ({@code 10 / Ne / Neon / 20.180})
     * in the top-right corner styled after the glowing crimson-red {@code Ne} logo.
     */
    public static void drawNeonElementBadge(DrawContext ctx, TextRenderer tr, int screenWidth) {
        int size = 56;
        int x = screenWidth - size - 12;
        int y = 12;

        // Subtle crimson outer glow + charcoal tile matching the logo background (#2C2929)
        fillRoundedRect(ctx, x - 2, y - 2, size + 4, size + 4, 6, 0x28FF3333);
        fillRoundedRect(ctx, x, y, size, size, 5, 0xCC221F21);
        drawRoundedRim(ctx, x, y, size, size, 5, 0xCCFF3B3B, 0x99FF3333, 0x88CC2222);

        // Atomic number (10) in top-left
        ctx.drawTextWithShadow(tr, "10", x + 5, y + 4, 0xFFFF5555);

        // Glowing crimson Ne logo centered
        int logoSize = 26;
        drawLogo(ctx, x + (size - logoSize) / 2, y + 12, logoSize);

        // Element name & atomic mass along bottom
        String name = "Neon";
        int nw = tr.getWidth(name);
        ctx.drawTextWithShadow(tr, name, x + (size - nw) / 2, y + 38, 0xFFFF4444);

        String mass = "20.18";
        int mw = tr.getWidth(mass);
        ctx.drawTextWithShadow(tr, mass, x + (size - mw) / 2, y + 46, 0xFFB8A8AA);
    }

    /**
     * Draws a smooth, straight, non-pixelated 1px line using a single GPU-rotated quad
     * via {@link Matrix3x2fStack} (orders of magnitude faster than per-pixel software lines).
     */
    public static void drawLine(DrawContext ctx, float x0, float y0, float x1, float y1, int color) {
        // Lines to far or near-plane-clipped points can end millions of pixels away; rotating a quad that long
        // wobbles and shears it. Cut the line to the screen (plus a small margin) first so it stays straight.
        float[] cut = ProjectionUtils.clipSegmentToRect(new float[]{x0, y0, x1, y1},
                -32f, -32f, ctx.getScaledWindowWidth() + 32f, ctx.getScaledWindowHeight() + 32f);
        if (cut == null) {
            return;
        }
        x0 = cut[0];
        y0 = cut[1];
        x1 = cut[2];
        y1 = cut[3];
        float dx = x1 - x0;
        float dy = y1 - y0;
        float length = (float) Math.hypot(dx, dy);
        if (length < 0.5f) {
            return;
        }
        float angle = (float) Math.atan2(dy, dx);
        Matrix3x2fStack matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x0, y0);
        matrices.rotate(angle);
        ctx.fill(0, 0, Math.max(1, Math.round(length)), 1, color);
        matrices.popMatrix();
    }

    /**
     * Projects all 8 corners of a 3D world-space AABB to screen space and draws its 12 straight wireframe edges.
     */
    public static void drawProjectedBox(
            DrawContext ctx,
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ,
            int scaledW, int scaledH,
            int color
    ) {
        double[][] c = {
                {minX, minY, minZ}, {maxX, minY, minZ}, {maxX, minY, maxZ}, {minX, minY, maxZ},
                {minX, maxY, minZ}, {maxX, maxY, minZ}, {maxX, maxY, maxZ}, {minX, maxY, maxZ}
        };
        // Each edge is clipped against the near plane individually so the box keeps drawing
        // when you are right next to it or standing inside it.
        for (int[] edge : BOX_EDGES) {
            double[] a = c[edge[0]];
            double[] b = c[edge[1]];
            float[] seg = ProjectionUtils.projectSegment(a[0], a[1], a[2], b[0], b[1], b[2], scaledW, scaledH);
            if (seg != null) {
                drawLine(ctx, seg[0], seg[1], seg[2], seg[3], color);
            }
        }
    }

    public static void drawLogo(DrawContext ctx, int x, int y, int size) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, LOGO_TEXTURE, x, y, 0.0f, 0.0f, size, size, size, size);
    }

    public static boolean isHovered(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static int lerpArgb(int c1, int c2, float t) {
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = (c2 >>> 24) & 0xFF, r2 = (c2 >>> 16) & 0xFF, g2 = (c2 >>> 8) & 0xFF, b2 = c2 & 0xFF;
        int a = Math.round(a1 + (a2 - a1) * t);
        int r = Math.round(r1 + (r2 - r1) * t);
        int g = Math.round(g1 + (g2 - g1) * t);
        int b = Math.round(b1 + (b2 - b1) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** Fills a convex polygon (flat screen xy coordinates) with scanline spans, clipped to the screen. */
    public static void fillConvexPolygon(DrawContext ctx, float[] pts, int screenW, int screenH, int color) {
        PolygonRasterizer.rasterize(pts, screenW, screenH, (x0, y, x1) -> ctx.fill(x0, y, x1, y + 1, color));
    }
}
