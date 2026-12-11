package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.event.events.Render2DEvent;
import com.neonclient.event.events.RenderCrosshairEvent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Dispatches {@link Render2DEvent} at the end of {@link InGameHud#render} while
 * respecting F1 ({@code hudHidden}) and F3 ({@code shouldShowDebugHud()}), and
 * dispatches {@link RenderCrosshairEvent} at {@link InGameHud#renderCrosshair}.
 */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void neon$onRenderHud(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (client == null || mc == null || mc.options.hudHidden || mc.getDebugHud().shouldShowDebugHud()) {
            return;
        }
        client.getEventBus().post(new Render2DEvent(context, tickCounter));
    }

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void neon$onRenderCrosshair(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client == null) {
            return;
        }
        RenderCrosshairEvent event = new RenderCrosshairEvent(context, tickCounter);
        client.getEventBus().post(event);
        if (event.isCancelled()) {
            ci.cancel();
        }
    }
}
