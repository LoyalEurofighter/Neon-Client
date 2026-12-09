package com.neonclient.mixin.client;

import com.neonclient.util.RenderUtils;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.SplashTextRenderer;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Customizes the Title Screen with the "NEON CLIENT ON TOP!" splash text,
 * a subtle dark gradient veil over the panorama, and a sleek Liquid Glass
 * frame behind the main menu button stack (no extra tooltip clutter).
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    @Shadow
    private SplashTextRenderer splashText;

    protected TitleScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void neon$setCustomSplash(CallbackInfo ci) {
        this.splashText = new SplashTextRenderer(Text.literal("NEON CLIENT ON TOP!"));
    }

    @Inject(method = "renderBackground", at = @At("TAIL"))
    private void neon$renderMainScreenGlass(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        // Subtle dark gradient veil so Liquid Glass buttons stay crisp over any panorama
        context.fillGradient(0, 0, this.width, this.height, 0x3C060912, 0x7604060B);

        // Sleek centered Liquid Glass card framing the main menu buttons
        int panelW = 224;
        int panelH = 148;
        int panelX = (this.width - panelW) / 2;
        int panelY = this.height / 4 + 38;
        if (panelY + panelH < this.height - 20) {
            RenderUtils.drawLiquidGlass(context, panelX, panelY, panelW, panelH, 0xFF4E7CFF);
        }
    }
}
