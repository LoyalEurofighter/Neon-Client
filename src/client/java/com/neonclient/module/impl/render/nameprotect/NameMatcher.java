/*
 * Derived from Anubis (https://github.com/4ldenz/Anubis-client), Copyright (c) 4ldenz,
 * licensed under the GNU General Public License v3.0 (GPL-3.0-only).
 * Ported to Neon Client (Yarn mappings, own settings/glue code) and modified.
 * This file remains under GPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package com.neonclient.module.impl.render.nameprotect;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Fast case-insensitive whole-word lookup of player names inside a string, mapped to aliases. */
public final class NameMatcher {
    public static final NameMatcher EMPTY = new NameMatcher(Map.of());
    public static final int MAX_NAME_LENGTH = 32;

    private final Map<String, String> mapping;
    private final String[] names;
    private final String[] aliases;
    private final int mask;
    private final long lengths;

    public NameMatcher(Map<String, String> nameToAlias) {
        Map<String, String> unique = new HashMap<>();
        List<String> keptNames = new ArrayList<>(nameToAlias.size());
        List<String> keptAliases = new ArrayList<>(nameToAlias.size());
        for (Map.Entry<String, String> e : nameToAlias.entrySet()) {
            String name = e.getKey();
            String alias = e.getValue();
            if (name == null || name.isEmpty() || name.length() > MAX_NAME_LENGTH || alias == null
                    || unique.putIfAbsent(name.toLowerCase(Locale.ROOT), alias) != null) {
                continue;
            }
            keptNames.add(name);
            keptAliases.add(alias);
        }
        int capacity = Integer.highestOneBit(Math.max(1, keptNames.size()) * 2) * 2;
        String[] tableNames = new String[capacity];
        String[] tableAliases = new String[capacity];
        long lengthBits = 0L;
        for (int i = 0; i < keptNames.size(); i++) {
            String name = keptNames.get(i);
            int slot = hash(name, 0, name.length()) & (capacity - 1);
            while (tableNames[slot] != null) {
                slot = (slot + 1) & (capacity - 1);
            }
            tableNames[slot] = name;
            tableAliases[slot] = keptAliases.get(i);
            lengthBits |= 1L << name.length();
        }
        this.mapping = Map.copyOf(unique);
        this.names = tableNames;
        this.aliases = tableAliases;
        this.mask = capacity - 1;
        this.lengths = lengthBits;
    }

    public boolean isEmpty() {
        return mapping.isEmpty();
    }

    public boolean sameMapping(NameMatcher other) {
        return other != null && mapping.equals(other.mapping);
    }

    public static boolean isNameChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_';
    }

    /** The username-like core of a raw string, or null if it is not a plausible name. */
    public static String nameCore(String raw) {
        if (raw == null) {
            return null;
        }
        int start = 0;
        int end = raw.length();
        while (start < end && !isNameChar(raw.charAt(start))) {
            start++;
        }
        while (end > start && !isNameChar(raw.charAt(end - 1))) {
            end--;
        }
        if (start == end || end - start > MAX_NAME_LENGTH) {
            return null;
        }
        for (int i = start; i < end; i++) {
            if (!isNameChar(raw.charAt(i))) {
                return null;
            }
        }
        return raw.substring(start, end);
    }

    /** Alias for text[start, end) if it is exactly a known name, else null. */
    public String aliasAt(String text, int start, int end) {
        int length = end - start;
        if (length <= 0 || length > MAX_NAME_LENGTH || (lengths & (1L << length)) == 0L) {
            return null;
        }
        int slot = hash(text, start, end) & mask;
        String name;
        while ((name = names[slot]) != null) {
            if (name.length() == length && name.regionMatches(true, 0, text, start, length)) {
                return aliases[slot];
            }
            slot = (slot + 1) & mask;
        }
        return null;
    }

    public record Match(int start, int end, String alias) {
    }

    /**
     * Finds every whole-word name in {@code text}. {@code segmentStarts} holds the start offset of each
     * styled piece (plus the total length at the end) so a name split across pieces is still found.
     */
    public List<Match> scan(String text, int[] segmentStarts, int segmentCount) {
        if (isEmpty() || text.isEmpty()) {
            return List.of();
        }
        List<Match> found = new ArrayList<>(2);
        int length = text.length();
        int segment = 0;
        int i = 0;
        while (i < length) {
            while (segment < segmentCount - 1 && segmentStarts[segment + 1] <= i) {
                segment++;
            }
            int segmentEnd = segmentStarts[segment + 1];
            char c = text.charAt(i);
            if (c == '§') {
                i += (i + 1 < segmentEnd) ? 2 : 1;
                continue;
            }
            if (!isNameChar(c)) {
                i++;
                continue;
            }
            int wordEnd = i + 1;
            while (wordEnd < length && isNameChar(text.charAt(wordEnd))) {
                wordEnd++;
            }
            String alias = aliasAt(text, i, wordEnd);
            if (alias != null) {
                found.add(new Match(i, wordEnd, alias));
            } else if (segmentEnd < wordEnd) {
                // the word continues into a later styled piece: try the name starting at each piece boundary
                for (int part = segment + 1; part < segmentCount && segmentStarts[part] < wordEnd; part++) {
                    int from = segmentStarts[part];
                    String tail = aliasAt(text, from, wordEnd);
                    if (tail != null) {
                        found.add(new Match(from, wordEnd, tail));
                        break;
                    }
                }
            }
            i = wordEnd;
        }
        return found;
    }

    public String replace(String text) {
        if (text == null || text.isEmpty() || isEmpty()) {
            return text;
        }
        List<Match> matches = scan(text, new int[]{0, text.length()}, 1);
        if (matches.isEmpty()) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length() + 16);
        int position = 0;
        for (Match m : matches) {
            out.append(text, position, m.start()).append(m.alias());
            position = m.end();
        }
        return out.append(text, position, text.length()).toString();
    }

    private static int hash(String text, int start, int end) {
        int h = 0;
        for (int i = start; i < end; i++) {
            char c = text.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                c = (char) (c + 32);
            }
            h = 31 * h + c;
        }
        return h ^ (h >>> 16);
    }
}
