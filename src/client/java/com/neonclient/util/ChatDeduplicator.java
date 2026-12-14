package com.neonclient.util;

import java.util.Locale;

/**
 * Pure-Java consecutive chat spam deduplicator and keyword matcher for
 * {@link com.neonclient.module.impl.misc.ChatUtilsModule}.
 */
public class ChatDeduplicator {
    private String lastMessage;
    private int repeatCount;

    /**
     * Records an incoming raw chat message string and returns its consecutive repeat count
     * ({@code 1} for a new message, {@code 2+} for consecutive duplicates).
     */
    public int record(String rawMessage) {
        if (rawMessage == null || rawMessage.isBlank()) {
            return 1;
        }
        if (rawMessage.equals(lastMessage)) {
            repeatCount++;
            return repeatCount;
        }
        lastMessage = rawMessage;
        repeatCount = 1;
        return 1;
    }

    public void reset() {
        lastMessage = null;
        repeatCount = 0;
    }

    /**
     * Case-insensitive check whether {@code text} contains any comma/semicolon-separated keyword.
     */
    public static boolean matchesAnyKeyword(String text, String keywordsCsv) {
        if (text == null || text.isEmpty() || keywordsCsv == null || keywordsCsv.isBlank()) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String token : keywordsCsv.split("[,;]+")) {
            String kw = token.trim().toLowerCase(Locale.ROOT);
            if (!kw.isEmpty() && lower.contains(kw)) {
                return true;
            }
        }
        return false;
    }
}
