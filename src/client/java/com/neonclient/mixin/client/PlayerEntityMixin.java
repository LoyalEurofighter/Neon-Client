package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.NeonClient;
import com.neonclient.module.impl.player.SafeWalkModule;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Conflict-free MixinExtras hook for {@link SafeWalkModule}.
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {
    @ModifyReturnValue(method = "clipAtLedge", at = @At("RETURN"))
    private boolean neon$safeWalkClipAtLedge(boolean original) {
        if (original) {
            return true;
        }
        if ((Object) this instanceof ClientPlayerEntity clientPlayer) {
            NeonClient client = NeonClient.getInstance();
            if (client != null) {
                SafeWalkModule safeWalk = client.getModuleManager().get(SafeWalkModule.class);
                if (safeWalk != null && safeWalk.shouldClipAtLedge(clientPlayer)) {
                    return true;
                }
            }
        }
        return false;
    }
}
