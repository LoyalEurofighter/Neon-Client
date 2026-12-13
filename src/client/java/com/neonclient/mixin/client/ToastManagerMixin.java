package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.event.events.ToastAddEvent;
import net.minecraft.client.toast.Toast;
import net.minecraft.client.toast.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Posts {@link ToastAddEvent} before {@link ToastManager#add(Toast)} queues a toast. */
@Mixin(ToastManager.class)
public class ToastManagerMixin {
    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void neon$onAddToast(Toast toast, CallbackInfo ci) {
        NeonClient neon = NeonClient.getInstance();
        if (neon == null || toast == null) {
            return;
        }
        ToastAddEvent event = neon.getEventBus().post(new ToastAddEvent(toast));
        if (event.isCancelled()) {
            ci.cancel();
        }
    }
}
