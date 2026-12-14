package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.AspectRatioModule;
import com.neonclient.module.impl.render.BetterHurtCamModule;
import com.neonclient.module.impl.render.NoBobbingModule;
import com.neonclient.module.impl.render.NoRenderModule;
import com.neonclient.module.impl.render.ZoomModule;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Conflict-free MixinExtras hooks for {@link ZoomModule}, {@link NoRenderModule},
 * {@link BetterHurtCamModule}, {@link NoBobbingModule}, and {@link AspectRatioModule}.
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
                return;
            }
            BetterHurtCamModule hurtCam = client.getModuleManager().get(BetterHurtCamModule.class);
            if (hurtCam != null && hurtCam.shouldCancelCompletely()) {
                ci.cancel();
            }
        }
    }

    @ModifyArg(
            method = "tiltViewWhenHurt",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/util/math/RotationAxis;rotationDegrees(F)Lorg/joml/Quaternionf;"
            ),
            index = 0
    )
    private float neon$scaleHurtCamDegrees(float degrees) {
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            BetterHurtCamModule hurtCam = client.getModuleManager().get(BetterHurtCamModule.class);
            if (hurtCam != null && hurtCam.isEnabled()) {
                return hurtCam.modifyHurtDegrees(degrees);
            }
        }
        return degrees;
    }

    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void neon$cancelViewBobbing(MatrixStack matrices, float tickProgress, CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            NoBobbingModule noBob = client.getModuleManager().get(NoBobbingModule.class);
            if (noBob != null && noBob.shouldCancelBob()) {
                ci.cancel();
            }
        }
    }

    @ModifyArg(
            method = "getBasicProjectionMatrix",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/joml/Matrix4f;perspective(FFFF)Lorg/joml/Matrix4f;"
            ),
            index = 1
    )
    private float neon$modifyAspectRatio(float aspect) {
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            AspectRatioModule aspectMod = client.getModuleManager().get(AspectRatioModule.class);
            if (aspectMod != null && aspectMod.isEnabled()) {
                return aspectMod.getEffectiveRatio(aspect);
            }
        }
        return aspect;
    }
}
