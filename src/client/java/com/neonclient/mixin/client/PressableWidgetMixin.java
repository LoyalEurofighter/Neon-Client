package com.neonclient.mixin.client;

import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Restyles all labeled {@link ButtonWidget}s across Minecraft screens (Title Screen,
 * Pause Menu, Options, World Select, Multiplayer) into sleek Liquid Glass buttons
 * with frosted translucent depth, top specular sheen, luminous glass rims, and
 * electric-blue hover accents.
 */
@Mixin(PressableWidget.class)
public abstract class PressableWidgetMixin extends ClickableWidget {
    protected PressableWidgetMixin(int x, int y, int width, int height, Text message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void neon$renderLiquidGlassButton(DrawContext ctx, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) {
            return;
        }
        if (!((Object) this instanceof ButtonWidget)) {
            return;
        }
        Text msg = this.getMessage();
        if (msg == null || msg.getString().isBlank()) {
            return;
        }

        int x = this.getX();
        int y = this.getY();
        int w = this.getWidth();
        int h = this.getHeight();
        boolean hovered = this.active && this.isHovered();

        // Ambient drop shadow
        ctx.fill(x + 1, y + 2, x + w + 1, y + h + 2, 0x3A000000);

        // Liquid Glass translucent gradient body
        int topFill = !this.active ? 0x420A0D14 : (hovered ? 0x901A2438 : 0x620E131E);
        int bottomFill = !this.active ? 0x5807090F : (hovered ? 0xAC111828 : 0x7E090C14);
        ctx.fillGradient(x, y, x + w, y + h, topFill, bottomFill);

        // Top-half liquid specular reflection sheen
        int sheenEnd = y + Math.max(2, h / 2);
        int sheenTop = !this.active ? 0x10FFFFFF : (hovered ? 0x3EFFFFFF : 0x26FFFFFF);
        ctx.fillGradient(x + 1, y + 1, x + w - 1, sheenEnd, sheenTop, 0x04FFFFFF);

        // Subtle inner bottom glow when hovered
        if (hovered) {
            ctx.fillGradient(x + 1, sheenEnd, x + w - 1, y + h - 1, 0x00000000, 0x3A4E7CFF);
        }

        // Luminous glass rim: crisp top highlight + translucent sides + hover accent
        int topRim = hovered ? 0x99A8C8FF : 0x64FFFFFF;
        int sideRim = hovered ? 0xAA4E7CFF : 0x38FFFFFF;
        int bottomRim = hovered ? 0xCC4E7CFF : 0x44000000;
        ctx.drawHorizontalLine(x, x + w - 1, y, topRim);
        ctx.drawHorizontalLine(x, x + w - 1, y + h - 1, bottomRim);
        ctx.drawVerticalLine(x, y, y + h - 1, sideRim);
        ctx.drawVerticalLine(x + w - 1, y, y + h - 1, sideRim);

        if (hovered) {
            ctx.fill(x + 1, y + 1, x + 3, y + h - 1, 0xFF4E7CFF);
        }

        // Centered label
        TextRenderer tr = mc.textRenderer;
        int textColor = this.active ? (hovered ? 0xFFFFFFFF : 0xFFE6ECF5) : 0xFF7B8598;
        int tw = tr.getWidth(msg);
        ctx.drawTextWithShadow(tr, msg, x + (w - tw) / 2, y + (h - tr.fontHeight) / 2 + 1, textColor);

        ci.cancel();
    }
}
