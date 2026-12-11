package com.neonclient.module.impl.render.nameprotect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Case-insensitive whole-word username matcher and replacer for {@code NameProtect}.
 */
public final class NameMatcher {
    public static final NameMatcher EMPTY = new NameMatcher(Collections.emptyMap());

    private record Rule(String needleLower, int length, String replacement) {
    }

    private final List<Rule> rules;

    public NameMatcher(Map<String, String> replacements) {
        if (replacements == null || replacements.isEmpty()) {
            this.rules = Collections.emptyList();
            return;
        }
        List<Rule> list = new ArrayList<>(replacements.size());
        for (Map.Entry<String, String> entry : replacements.entrySet()) {
            String key = entry.getKey();
            String val = entry.getValue();
            if (key == null || key.isEmpty() || val == null) {
                continue;
            }
            list.add(new Rule(key.toLowerCase(Locale.ROOT), key.length(), val));
        }
        // Match longest names first so prefixes don't shadow longer usernames
        list.sort(Comparator.comparingInt(Rule::length).reversed());
        this.rules = List.copyOf(list);
    }

    public boolean isEmpty() {
        return rules.isEmpty();
    }

    /**
     * Extracts the clean Minecraft username core from a raw string (stripping formatting codes
     * and surrounding punctuation/whitespace).
     */
    public static String nameCore(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\u00A7') {
                i++;
                continue;
            }
            if (isWordChar(c)) {
                sb.append(c);
            }
        }
        String core = sb.toString();
        return core.length() >= 2 ? core : null;
    }

    /**
     * Replaces all whole-word case-insensitive occurrences in {@code input}.
     * Returns the original {@code input} reference if no replacements were made.
     */
    public String replaceAll(String input) {
        if (input == null || input.isEmpty() || rules.isEmpty()) {
            return input;
        }
        String lower = input.toLowerCase(Locale.ROOT);
        StringBuilder out = null;
        int len = input.length();
        int i = 0;

        while (i < len) {
            Rule matched = null;
            if (i == 0 || !isWordChar(input.charAt(i - 1))) {
                for (Rule rule : rules) {
                    int end = i + rule.length;
                    if (end <= len
                            && lower.regionMatches(i, rule.needleLower, 0, rule.length)
                            && (end == len || !isWordChar(input.charAt(end)))) {
                        matched = rule;
                        break;
                    }
                }
            }
            if (matched != null) {
                if (out == null) {
                    out = new StringBuilder(len + 16);
                    out.append(input, 0, i);
                }
                out.append(matched.replacement);
                i += matched.length;
            } else {
                if (out != null) {
                    out.append(input.charAt(i));
                }
                i++;
            }
        }
        return out == null ? input : out.toString();
    }

    private static boolean isWordChar(char c) {
        return (c >= 'a' && c <= 'z')
                || (c >= 'A' && c <= 'Z')
                || (c >= '0' && c <= '9')
                || c == '_';
    }
}
