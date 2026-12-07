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
 * Renders a Liquid Glass Neon-Client branding badge with the mod logo on the Title Screen.
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    protected TitleScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void neon$renderTitleBadge(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        String label = "Neon-Client  |  Right Shift: Modules";
        int logoSize = 16;
        int w = logoSize + this.textRenderer.getWidth(label) + 16;
        int h = 22;
        int x = 8;
        int y = 8;

        RenderUtils.drawLiquidGlassAccent(context, x, y, w, h, 0xFFFF3344, false);
        RenderUtils.drawLogo(context, x + 5, y + 3, logoSize);
        context.drawTextWithShadow(this.textRenderer, label, x + logoSize + 10, y + 7, 0xFFF5F8FC);
    }
}
