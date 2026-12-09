package com.neonclient.mixin.client;

import com.neonclient.util.RenderUtils;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Customizes the Title Screen with a subtle translucent vignette, centered
 * transparent glass Neon-Client branding above the menu, and a bottom hint
 * (with no top-left badge clutter).
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    protected TitleScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "renderBackground", at = @At("TAIL"))
    private void neon$renderSubtleVignette(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        // Subtle dark gradient veil so transparent glass buttons stay crisp over any panorama
        context.fillGradient(0, 0, this.width, this.height, 0x4806080E, 0x7A04060A);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void neon$renderCleanBranding(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        // Centered subtle transparent pill above the copyright footer
        String hint = "NEON-CLIENT  •  RIGHT SHIFT FOR MODULES";
        int logoSize = 12;
        int w = logoSize + this.textRenderer.getWidth(hint) + 18;
        int h = 18;
        int x = (this.width - w) / 2;
        int y = this.height - 34;

        RenderUtils.drawLiquidGlass(context, x, y, w, h, 0xFF4E7CFF);
        RenderUtils.drawLogo(context, x + 5, y + 3, logoSize);
        context.drawTextWithShadow(this.textRenderer, hint, x + logoSize + 10, y + 5, 0xFFE6ECF5);
    }
}
