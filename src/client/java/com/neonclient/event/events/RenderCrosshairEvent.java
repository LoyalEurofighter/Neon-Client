package com.neonclient.event.events;

import com.neonclient.event.CancellableEvent;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

/**
 * Fired at the head of {@code InGameHud.renderCrosshair}.
 * Cancel to suppress the vanilla crosshair (used by Custom Crosshair).
 */
public final class RenderCrosshairEvent extends CancellableEvent {
    private final DrawContext context;
    private final RenderTickCounter tickCounter;

    public RenderCrosshairEvent(DrawContext context, RenderTickCounter tickCounter) {
        this.context = context;
        this.tickCounter = tickCounter;
    }

    public DrawContext getContext() {
        return context;
    }

    public RenderTickCounter getTickCounter() {
        return tickCounter;
    }
}
