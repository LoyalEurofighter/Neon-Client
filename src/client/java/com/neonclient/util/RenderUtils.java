package com.neonclient.util;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/**
 * 2D {@link DrawContext} rendering helpers including Liquid Glass (frosted translucent
 * specular glassmorphism) cards and the Neon-Client logo texture.
 */
public final class RenderUtils {
    public static final Identifier LOGO_TEXTURE = Identifier.of("neon-client", "icon.png");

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
     * Draws a frosted "Liquid Glass" translucent panel with soft drop shadow,
     * vertical specular sheen gradient, luminous glass rim, and subtle neon accent edge.
     */
    public static void drawLiquidGlass(DrawContext ctx, int x, int y, int width, int height, int accentColor) {
        if (width <= 2 || height <= 2) {
            return;
        }
        int x2 = x + width;
        int y2 = y + height;

        // Soft ambient drop shadow
        ctx.fill(x + 2, y + 2, x2 + 2, y2 + 2, 0x38000000);

        // Translucent frosted glass body gradient
        ctx.fillGradient(x, y, x2, y2, 0x6E161A24, 0x8A0B0E16);

        // Top-half liquid specular reflection sheen
        int sheenEnd = y + Math.max(2, height / 2);
        ctx.fillGradient(x + 1, y + 1, x2 - 1, sheenEnd, 0x34FFFFFF, 0x04FFFFFF);

        // Subtle colored inner glow along the bottom/left edge
        int glowColor = (accentColor & 0x00FFFFFF) | 0x26000000;
        ctx.fillGradient(x + 1, sheenEnd, x2 - 1, y2 - 1, 0x00000000, glowColor);

        // Luminous glass rim: bright top specular edge, translucent sides, dark bottom edge
        ctx.drawHorizontalLine(x, x2 - 1, y, 0x70FFFFFF);
        ctx.drawHorizontalLine(x, x2 - 1, y2 - 1, 0x40000000);
        ctx.drawVerticalLine(x, y, y2 - 1, 0x3AFFFFFF);
        ctx.drawVerticalLine(x2 - 1, y, y2 - 1, 0x28FFFFFF);
    }

    /**
     * Draws a compact Liquid Glass card with a glowing neon accent bar on the left or right edge.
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
        if (accentOnRight) {
            ctx.fill(x + width - 2, y + 1, x + width, y + height - 1, accentColor);
        } else {
            ctx.fill(x, y + 1, x + 2, y + height - 1, accentColor);
        }
    }

    /**
     * Draws the 768x768 Neon-Client logo texture scaled cleanly to {@code size x size}.
     */
    public static void drawLogo(DrawContext ctx, int x, int y, int size) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, LOGO_TEXTURE, x, y, 0.0f, 0.0f, size, size, size, size);
    }

    public static boolean isHovered(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
