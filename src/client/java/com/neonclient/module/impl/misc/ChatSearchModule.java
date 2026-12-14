package com.neonclient.module.impl.misc;

import com.neonclient.event.EventHandler;
import com.neonclient.event.events.ChatReceiveEvent;
import com.neonclient.module.Category;
import com.neonclient.module.Module;
import com.neonclient.setting.BooleanSetting;
import com.neonclient.setting.NumberSetting;
import net.minecraft.text.Text;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Feature #36: Ctrl+F search bar inside ChatScreen + raises vanilla chat history cap from 100 to 1000 lines.
 */
public class ChatSearchModule extends Module {
    public final NumberSetting maxHistory = addSetting(
            new NumberSetting("MaxHistory", "Expanded chat history line cap", 1000.0, 100.0, 2000.0, 100.0)
    );
    public final BooleanSetting caseSensitive = addSetting(
            new BooleanSetting("CaseSensitive", "Match exact letter casing when searching chat", false)
    );

    private final Deque<String> historyRing = new ArrayDeque<>();

    public ChatSearchModule() {
        super("ChatSearch", "Ctrl+F search overlay inside chat and expanded 1000-line chat history", Category.MISC);
    }

    @Override
    protected void onDisconnect() {
        historyRing.clear();
    }

    public int getHistoryCap() {
        return isEnabled() ? Math.max(100, maxHistory.getInt()) : 100;
    }

    public synchronized void recordLine(String line) {
        if (line == null || line.isBlank()) return;
        historyRing.addFirst(line);
        int cap = Math.max(100, maxHistory.getInt());
        while (historyRing.size() > cap) {
            historyRing.removeLast();
        }
    }

    public synchronized List<String> search(String query, int limit) {
        return filterMessages(new ArrayList<>(historyRing), query, caseSensitive.get(), limit);
    }

    public static List<String> filterMessages(List<String> messages, String query, boolean caseSensitive, int limit) {
        if (messages == null || messages.isEmpty() || query == null || query.isBlank()) {
            return List.of();
        }
        String needle = caseSensitive ? query.trim() : query.trim().toLowerCase(Locale.ROOT);
        int max = Math.max(1, limit);
        List<String> out = new ArrayList<>();
        for (String line : messages) {
            if (line == null) continue;
            String hay = caseSensitive ? line : line.toLowerCase(Locale.ROOT);
            if (hay.contains(needle)) {
                out.add(line);
                if (out.size() >= max) break;
            }
        }
        return out;
    }

    @EventHandler
    private void onChatReceive(ChatReceiveEvent event) {
        Text msg = event.getMessage();
        if (msg != null) {
            recordLine(msg.getString());
        }
    }
}
