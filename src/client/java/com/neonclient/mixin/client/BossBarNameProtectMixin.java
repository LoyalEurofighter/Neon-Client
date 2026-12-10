package com.neonclient.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.NameProtectModule;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Client-side only: NameProtect for boss bar titles. */
@Mixin(BossBar.class)
public abstract class BossBarNameProtectMixin {
    @ModifyReturnValue(method = "getName", at = @At("RETURN"))
    private Text neon$nameProtectBossBar(Text original) {
        NeonClient neon = NeonClient.getInstance();
        NameProtectModule module = neon == null ? null : neon.getModuleManager().get(NameProtectModule.class);
        if (module == null || !module.isEnabled() || !module.replacesBossBars()) {
            return original;
        }
        return module.protectChat(original);
    }
}
