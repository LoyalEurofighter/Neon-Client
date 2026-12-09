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
 * Customizes the Title Screen with the custom twilight voxel backdrop and
 * "NEON CLIENT ON TOP!" splash text so full-pill Liquid Glass buttons float
 * cleanly over the scenery.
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

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void neon$renderCustomBackdrop(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        RenderUtils.drawBackdrop(context, this.width, this.height);
        // Very light bottom gradient so copyright text stays readable without darkening the scenery
        context.fillGradient(0, 0, this.width, this.height, 0x1004060A, 0x3604060A);
        ci.cancel();
    }
}
