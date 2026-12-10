package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.module.impl.render.NameProtectModule;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Client-side only: replaces your real name with the NameProtect name in chat messages. */
@Mixin(ChatHud.class)
public abstract class ChatHudNameProtectMixin {
    @ModifyVariable(
            method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
            at = @At("HEAD"),
            argsOnly = true
    )
    private Text neon$nameProtectChat(Text message) {
        NeonClient neon = NeonClient.getInstance();
        NameProtectModule module = neon == null ? null : neon.getModuleManager().get(NameProtectModule.class);
        if (module == null || !module.isEnabled()) {
            return message;
        }
        return module.protectChat(message);
    }
}
