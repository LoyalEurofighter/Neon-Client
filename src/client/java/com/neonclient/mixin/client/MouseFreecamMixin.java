package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.neonclient.module.impl.render.FreeLookModule;
import com.neonclient.module.impl.render.FreecamModule;
import net.minecraft.client.Mouse;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** While freecam or freelook is on, the mouse steers the detached/orbit camera instead of your player. */
@Mixin(Mouse.class)
public abstract class MouseFreecamMixin {
    @WrapOperation(method = "updateMouse", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayerEntity;changeLookDirection(DD)V"))
    private void neon$freecamTurn(ClientPlayerEntity player, double yaw, double pitch, Operation<Void> original) {
        FreecamModule freecam = FreecamModule.active;
        if (freecam != null) {
            freecam.turn(yaw, pitch);
            return;
        }
        FreeLookModule freeLook = FreeLookModule.active;
        if (freeLook != null && freeLook.isEnabled()) {
            freeLook.turn(yaw, pitch);
            return;
        }
        original.call(player, yaw, pitch);
    }
}
