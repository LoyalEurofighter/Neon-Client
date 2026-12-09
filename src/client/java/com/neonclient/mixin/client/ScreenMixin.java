package com.neonclient.mixin.client;

import com.neonclient.util.RenderUtils;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces Minecraft's panorama background universally across all out-of-world menus
 * (Title Screen, Singleplayer, Multiplayer, Options, Realms, Mods) with the minimalist
 * custom backdrop and top-right Periodic Table Neon ({@code 10 Ne}) element badge.
 */
@Mixin(Screen.class)
public abstract class ScreenMixin {
    @Shadow
    public int width;

    @Shadow
    public int height;

    @Shadow
    protected TextRenderer textRenderer;

    @Inject(method = "renderPanoramaBackground", at = @At("HEAD"), cancellable = true)
    private void neon$renderUniversalBackdrop(DrawContext context, float deltaTicks, CallbackInfo ci) {
        RenderUtils.drawBackdrop(context, this.width, this.height);
        if (this.textRenderer != null) {
            RenderUtils.drawNeonElementBadge(context, this.textRenderer, this.width);
        }
        ci.cancel();
    }
}
