package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.NoFogModule;
import net.minecraft.client.render.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Replaces {@link FogRenderer.FogType#WORLD} with {@link FogRenderer.FogType#NONE} when {@link NoFogModule} is active. */
@Mixin(FogRenderer.class)
public class FogRendererMixin {
    @ModifyVariable(method = "getFogBuffer", at = @At("HEAD"), argsOnly = true)
    private FogRenderer.FogType neon$disableFog(FogRenderer.FogType type) {
        if (type == FogRenderer.FogType.WORLD) {
            NeonClient neon = NeonClient.getInstance();
            if (neon != null) {
                NoFogModule noFog = neon.getModuleManager().get(NoFogModule.class);
                if (noFog != null && noFog.shouldDisableFog()) {
                    return FogRenderer.FogType.NONE;
                }
            }
        }
        return type;
    }
}
