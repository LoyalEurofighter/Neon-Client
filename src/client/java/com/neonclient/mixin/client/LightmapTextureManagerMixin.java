package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.FullbrightModule;
import net.minecraft.client.render.LightmapTextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Conflict-free MixinExtras hook for {@link FullbrightModule}.
 * Avoids {@code @Redirect} and avoids mutating MC's clamped {@code SimpleOption} gamma.
 */
@Mixin(LightmapTextureManager.class)
public abstract class LightmapTextureManagerMixin {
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
