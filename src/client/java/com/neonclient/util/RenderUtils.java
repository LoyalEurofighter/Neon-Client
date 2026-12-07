package com.neonclient.util;

import net.minecraft.client.gui.DrawContext;

/**
 * 2D {@link DrawContext} rendering helpers to isolate UI drawing primitives.
 */
public final class RenderUtils {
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

    public static boolean isHovered(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
