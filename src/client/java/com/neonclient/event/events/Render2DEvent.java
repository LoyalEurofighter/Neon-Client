package com.neonclient.event.events;

import com.neonclient.event.Event;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

/**
 * Fired during 2D HUD rendering when neither F1 ({@code hudHidden}) nor F3 debug HUD is active.
 */
public final class Render2DEvent extends Event {
    private final DrawContext context;
    private final RenderTickCounter tickCounter;

    public Render2DEvent(DrawContext context, RenderTickCounter tickCounter) {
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
