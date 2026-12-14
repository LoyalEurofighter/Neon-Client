package com.neonclient.mixin.client;

import com.neonclient.util.RenderEnvironmentState;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.WeatherRendering;
import net.minecraft.client.render.state.WeatherRenderState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticlesMode;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses precipitation geometry, splash particles, and rain sound when clear weather override
 * is active, without mutating world weather state read by {@code WeatherNotifier}.
 */
@Mixin(WeatherRendering.class)
public abstract class WeatherRenderingMixin {
    @Inject(method = "buildPrecipitationPieces", at = @At("HEAD"), cancellable = true)
    private void neon$suppressPrecipitation(
            World world,
            int ticks,
            float delta,
            Vec3d pos,
            WeatherRenderState state,
            CallbackInfo ci
    ) {
        if (RenderEnvironmentState.shouldSuppressPrecipitation()) {
            ci.cancel();
        }
    }

    @Inject(method = "addParticlesAndSound", at = @At("HEAD"), cancellable = true)
    private void neon$suppressWeatherParticlesAndSound(
            ClientWorld world,
            Camera camera,
            int ticks,
            ParticlesMode particlesMode,
            int radius,
            CallbackInfo ci
    ) {
        if (RenderEnvironmentState.shouldSuppressPrecipitation()) {
            ci.cancel();
            return;
        }
        com.neonclient.NeonClient neon = com.neonclient.NeonClient.getInstance();
        if (neon != null) {
            com.neonclient.module.impl.render.WeatherParticlesOffModule mod =
                    neon.getModuleManager().get(com.neonclient.module.impl.render.WeatherParticlesOffModule.class);
            if (mod != null && mod.shouldSuppressSplash()) {
                ci.cancel();
            }
        }
    }
}
