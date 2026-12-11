package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.util.RenderEnvironmentState;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Render-scoped rain/thunder gradient override on {@link World}.
 * Strictly gated by {@link RenderEnvironmentState#isInRenderScope()} so {@code WeatherNotifier}
 * continues reading the real server weather state during gameplay ticks.
 */
@Mixin(World.class)
public abstract class WorldRenderWeatherMixin {
    @ModifyReturnValue(method = "getRainGradient", at = @At("RETURN"))
    private float neon$overrideRainGradient(float original) {
        return RenderEnvironmentState.resolveRainGradient(original);
    }

    @ModifyReturnValue(method = "getThunderGradient", at = @At("RETURN"))
    private float neon$overrideThunderGradient(float original) {
        return RenderEnvironmentState.resolveThunderGradient(original);
    }
}
