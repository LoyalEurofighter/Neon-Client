package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.NeonClient;
import com.neonclient.module.impl.misc.SlowSwingModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Client-side only: stretches the swing animation of the local player. */
@Mixin(LivingEntity.class)
public abstract class LivingEntitySlowSwingMixin {
    @ModifyReturnValue(method = "getHandSwingDuration", at = @At("RETURN"))
    private int neon$slowSwing(int original) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if ((Object) this != mc.player) {
            return original;
        }
        NeonClient neon = NeonClient.getInstance();
        SlowSwingModule module = neon == null ? null : neon.getModuleManager().get(SlowSwingModule.class);
        return module != null && module.isEnabled() ? module.modifiedSwingDuration(original) : original;
    }
}
