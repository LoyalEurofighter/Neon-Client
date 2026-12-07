package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.event.events.MouseButtonEvent;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public abstract class MouseMixin {
    @Inject(method = "onMouseButton", at = @At("HEAD"), cancellable = true)
    private void neon$onMouseButton(long window, MouseInput input, int action, CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client == null || input == null) {
            return;
        }
        MouseButtonEvent event = client.getEventBus().post(
                new MouseButtonEvent(input.button(), action, input.modifiers())
        );
        if (event.isCancelled()) {
            ci.cancel();
        }
    }
}
