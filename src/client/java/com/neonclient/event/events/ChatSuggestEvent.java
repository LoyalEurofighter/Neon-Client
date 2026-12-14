package com.neonclient.event.events;

import com.neonclient.event.Event;

import java.util.ArrayList;
import java.util.List;

/**
 * Fired from {@code ChatInputSuggestor.refresh()} when the chat input starts with {@code .}
 * so {@link com.neonclient.command.CommandManager} can provide tab-autocomplete suggestions.
 */
public final class ChatSuggestEvent extends Event {
    private final String input;
    private final int cursor;
    private int replaceStart;
    private final List<String> suggestions = new ArrayList<>();

    public ChatSuggestEvent(String input, int cursor) {
        this.input = input;
        this.cursor = cursor;
        this.replaceStart = 0;
    }

    public String getInput() {
        return input;
    }

    public int getCursor() {
        return cursor;
    }

    public int getReplaceStart() {
        return replaceStart;
    }

    public void setReplaceStart(int replaceStart) {
        this.replaceStart = Math.max(0, Math.min(cursor, replaceStart));
    }

    public void addSuggestion(String suggestion) {
        if (suggestion != null && !suggestion.isEmpty()) {
            suggestions.add(suggestion);
        }
    }

    public List<String> getSuggestions() {
        return suggestions;
    }
}
