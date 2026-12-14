package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.event.events.RenderTooltipEvent;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Shared hook for container tooltip previews (such as Shulker Box Tooltip Peek).
 */
@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {
    @Shadow
    @Nullable
    protected Slot focusedSlot;

    @Inject(method = "drawMouseoverTooltip", at = @At("HEAD"), cancellable = true)
    private void neon$onDrawMouseoverTooltip(DrawContext context, int x, int y, CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client == null || this.focusedSlot == null || !this.focusedSlot.hasStack()) {
            return;
        }
        ItemStack stack = this.focusedSlot.getStack();
        RenderTooltipEvent event = new RenderTooltipEvent(context, this.focusedSlot, stack, x, y);
        client.getEventBus().post(event);
        if (event.isCancelled()) {
            ci.cancel();
        }
    }
}
