package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.FullbrightModule;
import com.neonclient.util.RenderEnvironmentState;
import net.minecraft.client.render.LightmapTextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Conflict-free MixinExtras hook for {@link FullbrightModule} and render-scoped
 * lightmap time/weather evaluation.
 */
@Mixin(LightmapTextureManager.class)
public abstract class LightmapTextureManagerMixin {
    @Inject(method = "update", at = @At("HEAD"))
    private void neon$enterLightmapScope(float tickProgress, CallbackInfo ci) {
        RenderEnvironmentState.enterRenderScope();
    }

    @Inject(method = "update", at = @At("RETURN"))
    private void neon$exitLightmapScope(float tickProgress, CallbackInfo ci) {
        RenderEnvironmentState.exitRenderScope();
    }

    @ModifyExpressionValue(
            method = "update",
            at = @At(value = "INVOKE", target = "Ljava/lang/Double;floatValue()F", ordinal = 1)
    )
    private float neon$overrideGamma(float original) {
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            FullbrightModule fullbright = client.getModuleManager().get(FullbrightModule.class);
            if (fullbright != null && fullbright.isEnabled()) {
                return 16.0f;
            }
        }
        return original;
    }
}
