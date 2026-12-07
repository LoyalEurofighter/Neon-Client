package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.event.events.KeyEvent;
import net.minecraft.client.Keyboard;
import net.minecraft.client.input.KeyInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Keyboard.class)
public abstract class KeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void neon$onKey(long window, int action, KeyInput input, CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client == null || input == null) {
            return;
        }
        KeyEvent event = client.getEventBus().post(
                new KeyEvent(input.key(), input.scancode(), action, input.modifiers())
        );
        if (event.isCancelled()) {
            ci.cancel();
        }
    }
}
