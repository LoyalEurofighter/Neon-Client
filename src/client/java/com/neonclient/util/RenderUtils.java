package com.neonclient.util;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/**
 * 2D {@link DrawContext} rendering helpers including custom rounded-corner Liquid Glass
 * (frosted translucent specular glassmorphism), 2D lines, 3D-projected wireframe boxes,
 * and the Neon-Client logo texture.
 */
public final class RenderUtils {
    public static final Identifier LOGO_TEXTURE = Identifier.of("neon-client", "icon.png");
    public static final Identifier BACKDROP_TEXTURE = Identifier.of("neon-client", "textures/gui/backdrop.png");
    private static final float BACKDROP_ASPECT = 16.0f / 9.0f;

    // 12 edges of an axis-aligned 3D bounding box (indices into 8 corners)
    private static final int[][] BOX_EDGES = {
            {0, 1}, {1, 2}, {2, 3}, {3, 0}, // bottom face
            {4, 5}, {5, 6}, {6, 7}, {7, 4}, // top face
            {0, 4}, {1, 5}, {2, 6}, {3, 7}  // vertical pillars
    };

    private RenderUtils() {
    }

    public static void drawBorder(DrawContext ctx, int x, int y, int width, int height, int color) {
        if (width <= 0 || height <= 0) {
            return;
        }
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

    /**
     * Computes horizontal inset for a rounded corner row at distance {@code dy} from top/bottom edge.
     */
    private static int cornerInset(int dy, int radius) {
        if (radius <= 0 || dy >= radius) {
            return 0;
        }
        double dist = radius - dy - 0.5;
        double dx = radius - Math.sqrt(Math.max(0.0, radius * radius - dist * dist));
        return (int) Math.floor(dx);
    }

    /**
     * Fills a rounded rectangle using crisp per-row horizontal spans.
     */
    public static void fillRoundedRect(DrawContext ctx, int x, int y, int width, int height, int radius, int color) {
        if (width <= 0 || height <= 0) return;
        int r = Math.min(radius, Math.min(width / 2, height / 2));
        if (r <= 0) {
            ctx.fill(x, y, x + width, y + height, color);
            return;
        }
        // Top rounded rows
        for (int dy = 0; dy < r; dy++) {
            int inset = cornerInset(dy, r);
            ctx.fill(x + inset, y + dy, x + width - inset, y + dy + 1, color);
        }
        // Middle solid block
        if (height > r * 2) {
            ctx.fill(x, y + r, x + width, y + height - r, color);
        }
        // Bottom rounded rows
        for (int dy = 0; dy < r; dy++) {
            int inset = cornerInset(dy, r);
            int rowY = y + height - 1 - dy;
            ctx.fill(x + inset, rowY, x + width - inset, rowY + 1, color);
        }
    }

    /**
     * Fills a rounded rectangle with a smooth vertical ARGB gradient.
     */
    public static void fillRoundedGradient(DrawContext ctx, int x, int y, int width, int height, int radius, int topColor, int bottomColor) {
        if (width <= 0 || height <= 0) return;
        int r = Math.min(radius, Math.min(width / 2, height / 2));
        for (int row = 0; row < height; row++) {
            int dy = Math.min(row, height - 1 - row);
            int inset = cornerInset(dy, r);
            float t = height <= 1 ? 0.0f : (float) row / (float) (height - 1);
            int c = lerpArgb(topColor, bottomColor, t);
            ctx.fill(x + inset, y + row, x + width - inset, y + row + 1, c);
        }
    }

    /**
     * Draws a 1px rounded border with separate top highlight, side glass, and bottom shadow colors.
     */
    public static void drawRoundedRim(DrawContext ctx, int x, int y, int width, int height, int radius, int topColor, int sideColor, int bottomColor) {
        if (width <= 2 || height <= 2) return;
        int r = Math.min(radius, Math.min(width / 2, height / 2));

        // Top & bottom straight spans
        int topInset = cornerInset(0, r);
        ctx.fill(x + topInset, y, x + width - topInset, y + 1, topColor);
        ctx.fill(x + topInset, y + height - 1, x + width - topInset, y + height, bottomColor);

        // Rounded corner step pixels
        for (int dy = 1; dy < r; dy++) {
            int inset = cornerInset(dy, r);
            int prevInset = cornerInset(dy - 1, r);
            int span = Math.max(1, prevInset - inset);
            // Top corners
            ctx.fill(x + inset, y + dy, x + inset + span, y + dy + 1, topColor);
            ctx.fill(x + width - inset - span, y + dy, x + width - inset, y + dy + 1, topColor);
            // Bottom corners
            int by = y + height - 1 - dy;
            ctx.fill(x + inset, by, x + inset + span, by + 1, bottomColor);
            ctx.fill(x + width - inset - span, by, x + width - inset, by + 1, bottomColor);
        }

        // Left & right straight edges
        if (height > r * 2) {
            ctx.fill(x, y + r, x + 1, y + height - r, sideColor);
            ctx.fill(x + width - 1, y + r, x + width, y + height - r, sideColor);
        }
    }

    /**
     * Draws a custom rounded-corner "Liquid Glass" panel with soft rounded drop shadow,
     * frosted translucent depth gradient, curved top specular sheen, subtle bottom
     * accent refraction glow, and luminous glass rim.
     */
    public static void drawLiquidGlass(DrawContext ctx, int x, int y, int width, int height, int accentColor) {
        if (width <= 4 || height <= 4) {
            return;
        }
        int radius = Math.min(4, Math.min(width / 3, height / 3));

        // Soft rounded drop shadow
        fillRoundedRect(ctx, x + 1, y + 2, width, height, radius, 0x42000000);

        // Translucent frosted glass base gradient
        fillRoundedGradient(ctx, x, y, width, height, radius, 0x72181E2C, 0x8E0A0D16);

        // Curved top-half liquid specular reflection sheen
        int sheenH = Math.max(3, height / 2);
        fillRoundedGradient(ctx, x + 1, y + 1, width - 2, sheenH, Math.max(1, radius - 1), 0x3AFFFFFF, 0x04FFFFFF);

        // Subtle inner colored refraction glow near bottom
        int glowStart = y + height / 2;
        int glowH = height - (height / 2) - 1;
        if (glowH > 1) {
            int bottomGlow = (accentColor & 0x00FFFFFF) | 0x2E000000;
            fillRoundedGradient(ctx, x + 1, glowStart, width - 2, glowH, Math.max(1, radius - 1), 0x00000000, bottomGlow);
        }

        // Crisp luminous rounded glass rim
        drawRoundedRim(ctx, x, y, width, height, radius, 0x80FFFFFF, 0x3AFFFFFF, 0x52000000);
    }

    /**
     * Draws a custom rounded Liquid Glass panel with a sleek vertical neon accent pill on the left or right.
     */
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
     * Draws a full-pill capsule Liquid Glass button (used for Minecraft UI menus only,
     * keeping the in-game cheat HUD separate). Uses {@code radius = height / 2} for
     * smooth semicircular ends, ultra-clear translucent crystal glass body, top specular
     * highlight, subtle bottom bounce light, and luminous white glass rim.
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

        // Soft capsule drop shadow
        fillRoundedRect(ctx, x, y + 2, width, height, radius, 0x2A000000);

        // Ultra-clear translucent crystal glass body so world/backdrop shines through
        int topFill = !active ? 0x26080A0F : (hovered ? 0x4C1D2432 : 0x2A0E121A);
        int bottomFill = !active ? 0x3406080C : (hovered ? 0x5E121824 : 0x420A0D14);
        fillRoundedGradient(ctx, x, y, width, height, radius, topFill, bottomFill);

        // Top-half curved liquid specular reflection sheen
        int innerR = Math.max(1, radius - 1);
        int sheenH = Math.max(3, height / 2);
        int sheenTop = !active ? 0x10FFFFFF : (hovered ? 0x46FFFFFF : 0x30FFFFFF);
        fillRoundedGradient(ctx, x + 1, y + 1, width - 2, sheenH, innerR, sheenTop, 0x04FFFFFF);

        // Subtle bottom inner bounce light (glass lens refraction feel)
        int bounceH = Math.max(2, height / 3);
        int bounceBottom = !active ? 0x06FFFFFF : (hovered ? 0x28FFFFFF : 0x18FFFFFF);
        fillRoundedGradient(ctx, x + 1, y + height - bounceH - 1, width - 2, bounceH, innerR, 0x00FFFFFF, bounceBottom);

        // Crisp luminous white capsule glass rim all the way around
        int topRim = !active ? 0x38FFFFFF : (hovered ? 0xDCFFFFFF : 0x98FFFFFF);
        int sideRim = !active ? 0x28FFFFFF : (hovered ? 0xB8FFFFFF : 0x74FFFFFF);
        int bottomRim = !active ? 0x28FFFFFF : (hovered ? 0xA8FFFFFF : 0x6CFFFFFF);
        drawRoundedRim(ctx, x, y, width, height, radius, topRim, sideRim, bottomRim);
    }

    /**
     * Draws the custom 16:9 Title Screen backdrop cover-fit across the entire screen
     * without stretching at any window aspect ratio.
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
     * Draws a crisp 1px 2D line using Bresenham's algorithm (Sodium & Iris-safe via {@link DrawContext}).
     */
    public static void drawLine(DrawContext ctx, int x0, int y0, int x1, int y1, int color) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;

        int steps = 0;
        int maxSteps = dx + dy + 2;
        while (steps++ <= maxSteps) {
            ctx.fill(x0, y0, x0 + 1, y0 + 1, color);
            if (x0 == x1 && y0 == y1) break;
            int e2 = err << 1;
            if (e2 > -dy) {
                err -= dy;
                x0 += sx;
            }
            if (e2 < dx) {
                err += dx;
                y0 += sy;
            }
        }
    }

    /**
     * Projects all 8 corners of a 3D world-space AABB to screen space and draws its 12 wireframe edges.
     */
    public static void drawProjectedBox(
            DrawContext ctx,
            double minX, double minY, double minZ,
            double maxX, double maxY, double maxZ,
            int scaledW, int scaledH,
            int color
    ) {
        ProjectionUtils.ScreenPoint[] pts = new ProjectionUtils.ScreenPoint[8];
        pts[0] = ProjectionUtils.projectToScreen(minX, minY, minZ, scaledW, scaledH);
        pts[1] = ProjectionUtils.projectToScreen(maxX, minY, minZ, scaledW, scaledH);
        pts[2] = ProjectionUtils.projectToScreen(maxX, minY, maxZ, scaledW, scaledH);
        pts[3] = ProjectionUtils.projectToScreen(minX, minY, maxZ, scaledW, scaledH);
        pts[4] = ProjectionUtils.projectToScreen(minX, maxY, minZ, scaledW, scaledH);
        pts[5] = ProjectionUtils.projectToScreen(maxX, maxY, minZ, scaledW, scaledH);
        pts[6] = ProjectionUtils.projectToScreen(maxX, maxY, maxZ, scaledW, scaledH);
        pts[7] = ProjectionUtils.projectToScreen(minX, maxY, maxZ, scaledW, scaledH);

        for (int[] edge : BOX_EDGES) {
            ProjectionUtils.ScreenPoint a = pts[edge[0]];
            ProjectionUtils.ScreenPoint b = pts[edge[1]];
            if (a != null && b != null) {
                drawLine(ctx, Math.round(a.x()), Math.round(a.y()), Math.round(b.x()), Math.round(b.y()), color);
            }
        }
    }

    /**
     * Draws the Neon-Client logo texture scaled cleanly to {@code size x size}.
     */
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
}
