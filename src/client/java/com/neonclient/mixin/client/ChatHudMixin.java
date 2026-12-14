package com.neonclient.mixin.client;

import com.neonclient.NeonClient;
import com.neonclient.event.events.ChatReceiveEvent;
import com.neonclient.module.impl.misc.ChatSearchModule;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.client.gui.hud.MessageIndicator;
import net.minecraft.network.message.MessageSignatureData;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Shared hook on {@link ChatHud} exposing incoming messages and chat history for
 * deduplication ({@code [x3]}), timestamps, click-to-copy, keyword highlight pings,
 * and expanded 1000-line history for {@link ChatSearchModule}.
 */
@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
    @Shadow
    @Final
    private List<ChatHudLine> messages;

    @Shadow
    private void refresh() {
    }

    @Shadow
    public abstract void addMessage(Text message, @Nullable MessageSignatureData signatureData, @Nullable MessageIndicator indicator);

    @Unique
    private boolean neon$reentrant;

    @ModifyConstant(
            method = {
                    "addMessage(Lnet/minecraft/client/gui/hud/ChatHudLine;)V",
                    "addVisibleMessage(Lnet/minecraft/client/gui/hud/ChatHudLine;)V"
            },
            constant = @Constant(intValue = 100)
    )
    private int neon$expandHistoryCap(int original) {
        NeonClient client = NeonClient.getInstance();
        if (client != null) {
            ChatSearchModule search = client.getModuleManager().get(ChatSearchModule.class);
            if (search != null && search.isEnabled()) {
                return search.getHistoryCap();
            }
        }
        return original;
    }

    @Inject(
            method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void neon$onAddMessage(
            Text message,
            @Nullable MessageSignatureData signatureData,
            @Nullable MessageIndicator indicator,
            CallbackInfo ci
    ) {
        if (this.neon$reentrant || message == null) {
            return;
        }
        NeonClient client = NeonClient.getInstance();
        if (client == null) {
            return;
        }
        ChatReceiveEvent event = new ChatReceiveEvent(message, this.messages, this::refresh);
        client.getEventBus().post(event);

        if (event.isHistoryModified()) {
            this.refresh();
        }
        if (event.isCancelled()) {
            ci.cancel();
            return;
        }
        Text updated = event.getMessage();
        if (updated != null && updated != message) {
            ci.cancel();
            this.neon$reentrant = true;
            try {
                this.addMessage(updated, signatureData, indicator);
            } finally {
                this.neon$reentrant = false;
            }
        }
    }
}
