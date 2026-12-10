package com.neonclient.mixin.client;

import com.neonclient.module.impl.render.FreecamModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mouse wheel changes the freecam speed instead of scrolling the hotbar. */
@Mixin(Mouse.class)
public abstract class MouseScrollFreecamMixin {
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void neon$freecamScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        FreecamModule freecam = FreecamModule.active;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (freecam == null || vertical == 0.0 || window != mc.getWindow().getHandle()
                || mc.currentScreen != null || mc.getOverlay() != null) {
            return;
        }
        if (freecam.scroll(vertical)) {
            ci.cancel();
        }
    }
}
