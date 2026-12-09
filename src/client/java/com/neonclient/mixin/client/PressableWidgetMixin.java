package com.neonclient.mixin.client;

import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Restyles Title Screen buttons into sleek transparent glass buttons with subtle
 * specular sheen, crisp translucent borders, and glowing hover accents.
 */
@Mixin(PressableWidget.class)
public abstract class PressableWidgetMixin extends ClickableWidget {
    protected PressableWidgetMixin(int x, int y, int width, int height, Text message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void neon$renderTransparentTitleButton(DrawContext ctx, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || !(mc.currentScreen instanceof TitleScreen)) {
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

        // Soft ambient drop shadow
        ctx.fill(x + 1, y + 2, x + w + 1, y + h + 2, 0x36000000);

        // Transparent frosted glass body
        int topFill = hovered ? 0x8C1A2234 : 0x580C1018;
        int bottomFill = hovered ? 0xA8121826 : 0x74080B12;
        ctx.fillGradient(x, y, x + w, y + h, topFill, bottomFill);

        // Top-half liquid specular sheen
        int sheenEnd = y + Math.max(2, h / 2);
        ctx.fillGradient(x + 1, y + 1, x + w - 1, sheenEnd, hovered ? 0x34FFFFFF : 0x1EFFFFFF, 0x03FFFFFF);

        // Crisp translucent glass border (lights up on hover)
        int borderColor = hovered ? 0xCC4E7CFF : 0x48FFFFFF;
        RenderUtils.drawBorder(ctx, x, y, w, h, borderColor);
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
