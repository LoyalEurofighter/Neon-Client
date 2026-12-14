package com.neonclient.event.events;

import com.neonclient.event.CancellableEvent;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.text.Text;

import java.util.List;

/**
 * Fired when a message is about to be added to {@code ChatHud}.
 * Listeners may transform {@link #getMessage()} (timestamps, click-to-copy style, keyword highlights),
 * inspect/prune {@link #getHistory()} for spam deduplication ({@code [x3]}), or cancel the message.
 */
public final class ChatReceiveEvent extends CancellableEvent {
    private Text message;
    private final List<ChatHudLine> history;
    private final Runnable refreshAction;
    private boolean historyModified;

    public ChatReceiveEvent(Text message, List<ChatHudLine> history, Runnable refreshAction) {
        this.message = message;
        this.history = history;
        this.refreshAction = refreshAction;
    }

    public Text getMessage() {
        return message;
    }

    public void setMessage(Text message) {
        this.message = message;
    }

    public List<ChatHudLine> getHistory() {
        return history;
    }

    /** Marks that {@link #getHistory()} was mutated and {@code ChatHud.refresh()} should be invoked. */
    public void markHistoryModified() {
        this.historyModified = true;
    }

    public boolean isHistoryModified() {
        return historyModified;
    }

    public void refreshChatHud() {
        if (refreshAction != null) {
            refreshAction.run();
        }
    }
}
