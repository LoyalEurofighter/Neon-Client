package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts outgoing chat messages starting with {@code .} for {@link com.neonclient.command.CommandManager}.
 */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    @Inject(method = "sendChatMessage", at = @At("HEAD"), cancellable = true)
    private void neon$onSendChatMessage(String content, CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client != null && client.getCommandManager().handleChatMessage(content)) {
            ci.cancel();
        }
    }
}
