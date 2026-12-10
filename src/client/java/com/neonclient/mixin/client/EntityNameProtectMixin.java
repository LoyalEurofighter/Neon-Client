package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.NameProtectModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Client-side only: name labels above players (yourself in third person / freecam, and other players). */
@Mixin(Entity.class)
public abstract class EntityNameProtectMixin {
    @ModifyReturnValue(method = "getDisplayName", at = @At("RETURN"))
    private Text neon$nameProtectLabel(Text original) {
        Entity self = (Entity) (Object) this;
        if (!(self instanceof PlayerEntity)) {
            return original;
        }
        NeonClient neon = NeonClient.getInstance();
        NameProtectModule module = neon == null ? null : neon.getModuleManager().get(NameProtectModule.class);
        if (module == null || !module.isEnabled()) {
            return original;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && self == mc.player && module.customizesSelf()) {
            Text replaced = module.buildName();
            return replaced != null ? replaced : original;
        }
        return module.protectChat(original);
    }
}
