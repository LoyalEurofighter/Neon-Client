package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.ZoomModule;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Conflict-free MixinExtras hook for {@link ZoomModule} FOV interpolation.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @ModifyReturnValue(method = "getFov", at = @At("RETURN"))
    private float neon$modifyFov(float original) {
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            ZoomModule zoom = client.getModuleManager().get(ZoomModule.class);
            if (zoom != null) {
                return zoom.modifyFov(original);
            }
        }
        return original;
    }
}
