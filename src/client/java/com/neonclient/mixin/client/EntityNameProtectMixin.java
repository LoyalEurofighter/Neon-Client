package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.NameProtectModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Client-side only: the name label above your own player (third person / freecam). */
@Mixin(Entity.class)
public abstract class EntityNameProtectMixin {
    @ModifyReturnValue(method = "getDisplayName", at = @At("RETURN"))
    private Text neon$nameProtectLabel(Text original) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || (Object) this != mc.player) {
            return original;
        }
        NeonClient neon = NeonClient.getInstance();
        NameProtectModule module = neon == null ? null : neon.getModuleManager().get(NameProtectModule.class);
        if (module == null || !module.isEnabled()) {
            return original;
        }
        Text replaced = module.buildName();
        return replaced != null ? replaced : original;
    }
}
