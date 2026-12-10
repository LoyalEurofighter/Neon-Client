package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.NameProtectModule;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Client-side only: NameProtect for action bar messages. */
@Mixin(InGameHud.class)
public abstract class InGameHudNameProtectMixin {
    @ModifyVariable(method = "setOverlayMessage", at = @At("HEAD"), argsOnly = true)
    private Text neon$nameProtectActionBar(Text message) {
        NeonClient neon = NeonClient.getInstance();
        NameProtectModule module = neon == null ? null : neon.getModuleManager().get(NameProtectModule.class);
        if (module == null || !module.isEnabled() || !module.replacesActionBar()) {
            return message;
        }
        return module.protectChat(message);
    }
}
