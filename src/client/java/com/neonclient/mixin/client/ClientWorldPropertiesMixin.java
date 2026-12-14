package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.util.RenderEnvironmentState;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Render-scoped time-of-day override on {@link ClientWorld.Properties#getTimeOfDay()}.
 * Only active inside world/lightmap rendering so gameplay ticks continue reading real world time.
 */
@Mixin(ClientWorld.Properties.class)
public abstract class ClientWorldPropertiesMixin {
    @ModifyReturnValue(method = "getTimeOfDay", at = @At("RETURN"))
    private long neon$overrideRenderTimeOfDay(long original) {
        if (RenderEnvironmentState.isTimeOverrideActive()) {
            return RenderEnvironmentState.getOverrideTimeOfDay();
        }
        return original;
    }
}
