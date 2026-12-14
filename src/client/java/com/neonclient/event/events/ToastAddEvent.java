package com.neonclient.event.events;

import com.neonclient.event.CancellableEvent;
import net.minecraft.client.toast.Toast;

/** Fired before a toast is added to {@link net.minecraft.client.toast.ToastManager}. */
public class ToastAddEvent extends CancellableEvent {
    private final Toast toast;

    public ToastAddEvent(Toast toast) {
        this.toast = toast;
    }

    public Toast getToast() {
        return toast;
    }
}
