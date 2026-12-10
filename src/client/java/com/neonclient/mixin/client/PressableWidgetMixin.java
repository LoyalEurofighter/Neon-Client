package com.neonclient.mixin.client;

import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Restyles all labeled {@link ButtonWidget}s across Minecraft screens into custom
 * rounded-corner Liquid Glass buttons with specular sheen and electric-blue hover glow.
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
        Object self = this;
        if (!(self instanceof ButtonWidget) && !(self instanceof CyclingButtonWidget<?>)) {
            return;
        }
        Text msg = this.getMessage();
        if (msg == null || msg.getString().isBlank()) {
            return;
        }

        // Narrow icon-only buttons (lock, accessibility, language) keep vanilla rendering
        // so their icon shows instead of an overflowing narration text.
        if (this.getWidth() < 40) {
            return;
        }

        int x = this.getX();
        int y = this.getY();
        int w = this.getWidth();
        int h = this.getHeight();
        boolean hovered = this.active && this.isHovered();

        RenderUtils.drawLiquidGlassButton(ctx, x, y, w, h, this.active, hovered, 0xFF4E7CFF);

        TextRenderer tr = mc.textRenderer;
        int textColor = this.active ? (hovered ? 0xFFFFFFFF : 0xFFE6ECF5) : 0xFF7B8598;
        String full = msg.getString();
        int maxW = w - 12;
        if (tr.getWidth(full) > maxW) {
            full = tr.trimToWidth(full, maxW - tr.getWidth("...")) + "...";
        }
        int tw = tr.getWidth(full);
        ctx.drawTextWithShadow(tr, full, x + (w - tw) / 2, y + (h - tr.fontHeight) / 2 + 1, textColor);

        ci.cancel();
    }
}
