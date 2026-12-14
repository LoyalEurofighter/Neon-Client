package com.neonclient.mixin.client;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.neonclient.NeonClient;
import com.neonclient.event.events.ChatSuggestEvent;
import net.minecraft.client.gui.screen.ChatInputSuggestor;
import net.minecraft.client.gui.widget.TextFieldWidget;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.CompletableFuture;

/**
 * Shared hook on {@link ChatInputSuggestor} enabling tab-autocomplete for {@code .} client commands.
 */
@Mixin(ChatInputSuggestor.class)
public abstract class ChatInputSuggestorMixin {
    @Shadow
    @Final
    TextFieldWidget textField;

    @Shadow
    @Nullable
    private CompletableFuture<Suggestions> pendingSuggestions;

    @Shadow
    public abstract void show(boolean narrateFirstSuggestion);

    @Inject(method = "refresh", at = @At("TAIL"))
    private void neon$onRefreshSuggestions(CallbackInfo ci) {
        NeonClient client = NeonClient.getInstance();
        if (client == null || this.textField == null) {
            return;
        }
        String text = this.textField.getText();
        if (text == null || !text.startsWith(".")) {
            return;
        }
        int cursor = Math.min(this.textField.getCursor(), text.length());
        ChatSuggestEvent event = new ChatSuggestEvent(text, cursor);
        client.getEventBus().post(event);
        if (event.getSuggestions().isEmpty()) {
            return;
        }
        SuggestionsBuilder builder = new SuggestionsBuilder(text, event.getReplaceStart());
        for (String suggestion : event.getSuggestions()) {
            builder.suggest(suggestion);
        }
        this.pendingSuggestions = builder.buildFuture();
        this.show(false);
    }
}
