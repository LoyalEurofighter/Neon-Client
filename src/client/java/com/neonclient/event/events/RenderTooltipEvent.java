package com.neonclient.event.events;

import com.neonclient.event.CancellableEvent;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;

/**
 * Fired at the head of {@code HandledScreen.drawMouseoverTooltip} when hovering a non-empty slot.
 * Listeners (e.g. Shulker Box Tooltip Peek) may draw a custom tooltip and optionally cancel
 * the default vanilla tooltip.
 */
public final class RenderTooltipEvent extends CancellableEvent {
    private final DrawContext context;
    private final Slot slot;
    private final ItemStack stack;
    private final int mouseX;
    private final int mouseY;

    public RenderTooltipEvent(DrawContext context, Slot slot, ItemStack stack, int mouseX, int mouseY) {
        this.context = context;
        this.slot = slot;
        this.stack = stack;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
    }

    public DrawContext getContext() {
        return context;
    }

    public Slot getSlot() {
        return slot;
    }

    public ItemStack getStack() {
        return stack;
    }

    public int getMouseX() {
        return mouseX;
    }

    public int getMouseY() {
        return mouseY;
    }
}
