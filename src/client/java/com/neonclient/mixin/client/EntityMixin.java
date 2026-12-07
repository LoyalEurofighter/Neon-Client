package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.EspModule;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Conflict-free MixinExtras hook for {@link EspModule} outline colors.
 */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @ModifyReturnValue(method = "getTeamColorValue", at = @At("RETURN"))
    private int neon$espOutlineColor(int original) {
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            EspModule esp = client.getModuleManager().get(EspModule.class);
            if (esp != null && esp.isEnabled()) {
                int color = esp.getOutlineColorRgb((Entity) (Object) this);
                if (color >= 0) {
                    return color;
                }
            }
        }
        return original;
    }
}
