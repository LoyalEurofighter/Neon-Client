package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.NoRenderModule;
import com.neonclient.module.impl.render.ZoomModule;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Conflict-free MixinExtras hooks for {@link ZoomModule} FOV interpolation and
 * {@link NoRenderModule} hurt camera tilt suppression.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @ModifyReturnValue(method = "getFov", at = @At("RETURN"))
    private float neon$modifyFov(float original, Camera camera, float tickProgress, boolean changingFov) {
        if (!changingFov) {
            return original;
        }
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            ZoomModule zoom = client.getModuleManager().get(ZoomModule.class);
            if (zoom != null) {
                return zoom.modifyFov(original);
            }
        }
        return original;
    }

    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
    private void neon$cancelHurtCam(MatrixStack matrices, float tickProgress, CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            NoRenderModule noRender = client.getModuleManager().get(NoRenderModule.class);
            if (noRender != null && noRender.isEnabled() && noRender.noHurtCam.get()) {
                ci.cancel();
            }
        }
    }
}
