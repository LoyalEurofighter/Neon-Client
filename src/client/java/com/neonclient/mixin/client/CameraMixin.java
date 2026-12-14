package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.FreeLookModule;
import com.neonclient.module.impl.render.FreecamModule;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Conflict-free camera hook for {@link FreecamModule} and {@link FreeLookModule}.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setPos(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update", at = @At("TAIL"))
    private void neon$updateFreecam(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            FreecamModule freecam = client.getModuleManager().get(FreecamModule.class);
            if (freecam != null && freecam.isEnabled()) {
                this.setPos(
                        freecam.getInterpolatedX(tickProgress),
                        freecam.getInterpolatedY(tickProgress),
                        freecam.getInterpolatedZ(tickProgress)
                );
                this.setRotation(freecam.getCamYaw(), freecam.getCamPitch());
                return;
            }
            FreeLookModule freeLook = FreeLookModule.active;
            if (freeLook != null && freeLook.isEnabled()) {
                this.setRotation(freeLook.getCamYaw(), freeLook.getCamPitch());
            }
        }
    }

    @ModifyReturnValue(method = "isThirdPerson", at = @At("RETURN"))
    private boolean neon$freecamShowSelf(boolean original) {
        if (original) {
            return true;
        }
        FreecamModule freecam = FreecamModule.active;
        return freecam != null && freecam.showsBody();
    }
}
