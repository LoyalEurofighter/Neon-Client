package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.FreecamModule;
import com.neonclient.module.impl.render.SmoothZoomScrollModule;
import com.neonclient.module.impl.render.ZoomModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mouse wheel adjusts freecam speed or SmoothZoomScroll magnification instead of scrolling the hotbar. */
@Mixin(Mouse.class)
public abstract class MouseScrollFreecamMixin {
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void neon$freecamScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (vertical == 0.0 || window != mc.getWindow().getHandle()
                || mc.currentScreen != null || mc.getOverlay() != null) {
            return;
        }
        FreecamModule freecam = FreecamModule.active;
        if (freecam != null && freecam.scroll(vertical)) {
            ci.cancel();
            return;
        }
        NeonClient neon = NeonClient.getInstance();
        if (neon != null) {
            ZoomModule zoom = neon.getModuleManager().get(ZoomModule.class);
            SmoothZoomScrollModule scrollMod = neon.getModuleManager().get(SmoothZoomScrollModule.class);
            if (zoom != null && zoom.isEnabled() && scrollMod != null && scrollMod.isEnabled()) {
                scrollMod.onScroll(vertical, zoom.getBaseTargetFov());
                ci.cancel();
            }
        }
    }
}
