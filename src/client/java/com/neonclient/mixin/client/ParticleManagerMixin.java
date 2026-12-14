package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.ParticleLimiterModule;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.particle.ParticleEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Drops excess explosion/potion/totem particles when {@link ParticleLimiterModule} is active. */
@Mixin(ParticleManager.class)
public class ParticleManagerMixin {
    @Inject(
            method = "addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)Lnet/minecraft/client/particle/Particle;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void neon$limitParticles(
            ParticleEffect parameters,
            double x, double y, double z,
            double velocityX, double velocityY, double velocityZ,
            CallbackInfoReturnable<Particle> cir
    ) {
        NeonClient neon = NeonClient.getInstance();
        if (neon == null) return;
        ParticleLimiterModule mod = neon.getModuleManager().get(ParticleLimiterModule.class);
        if (mod != null && mod.shouldDropParticle(parameters)) {
            cir.setReturnValue(null);
        }
    }
}
