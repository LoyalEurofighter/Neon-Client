package com.neonclient.mixin.client;

import com.neonclient.util.RenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Restyles vanilla sliders (FOV, volume, ...) as rounded glass pills with an accent fill. */
@Mixin(SliderWidget.class)
public abstract class SliderWidgetMixin extends ClickableWidget {
    @Shadow
    protected double value;

    protected SliderWidgetMixin(int x, int y, int width, int height, Text message) {
        super(x, y, width, height, message);
    }

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void neon$renderGlassSlider(DrawContext ctx, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) {
            return;
        }
        int x = this.getX();
        int y = this.getY();
        int w = this.getWidth();
        int h = this.getHeight();
        boolean hovered = this.active && this.isHovered();

        RenderUtils.drawLiquidGlassButton(ctx, x, y, w, h, this.active, hovered, 0xFF4E7CFF);

        int radius = Math.max(2, h / 2);
        int innerW = w - 4;
        int fillW = (int) Math.round(innerW * Math.max(0.0, Math.min(1.0, this.value)));
        if (fillW > 2) {
            RenderUtils.fillRoundedRect(ctx, x + 2, y + 2, fillW, h - 4, Math.max(1, radius - 2), 0x554E7CFF);
        }
        int knobX = x + 2 + Math.max(0, Math.min(innerW - 4, fillW - 2));
        RenderUtils.fillRoundedRect(ctx, knobX, y + 2, 4, h - 4, 2, this.active ? 0xFFFFFFFF : 0xFF7B8598);

        TextRenderer tr = mc.textRenderer;
        String full = this.getMessage().getString();
        int maxW = w - 12;
        if (tr.getWidth(full) > maxW) {
            full = tr.trimToWidth(full, maxW - tr.getWidth("...")) + "...";
        }
        int tw = tr.getWidth(full);
        ctx.drawTextWithShadow(tr, full, x + (w - tw) / 2, y + (h - tr.fontHeight) / 2 + 1,
                this.active ? 0xFFF3F6FB : 0xFF7B8598);
        ci.cancel();
    }
}
