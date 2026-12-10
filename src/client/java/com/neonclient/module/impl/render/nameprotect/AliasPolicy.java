/*
 * Derived from Anubis (https://github.com/4ldenz/Anubis-client), Copyright (c) 4ldenz,
 * licensed under the GNU General Public License v3.0 (GPL-3.0-only).
 * Ported to Neon Client (Yarn mappings, own settings/glue code) and modified.
 * This file remains under GPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package com.neonclient.module.impl.render.nameprotect;

import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Decides which aliases are allowed. Refuses aliases that read like a staff / server title or that
 * look like the name of another player, so the alias cannot be used to pose as someone else.
 */
public final class AliasPolicy {
    public static final int MAX_LENGTH = 16;
    private static final int MIN_GLUED_NAME = 4;
    private static final String[] STAFF_FRAGMENTS = skeletons(
            "admin", "owner", "moderat", "staff", "helper", "founder", "manager", "develop",
            "console", "support", "operator", "official", "windsmp");
    private static final Set<String> STAFF_WORDS = Set.of(skeletons(
            "mod", "mods", "srmod", "jrmod", "trialmod", "headmod", "dev", "devs", "op", "ops",
            "server", "system", "builder"));

    private AliasPolicy() {
    }

    public enum Refusal {
        STAFF_TITLE("it reads like a staff or server title"),
        PLAYER_NAME("it looks like the name of another player on this server");

        private final String reason;

        Refusal(String reason) {
            this.reason = reason;
        }

        public String reason() {
            return reason;
        }
    }

    /** Keeps only name characters (and single spaces), at most {@link #MAX_LENGTH} long. */
    public static String sanitize(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder clean = new StringBuilder(Math.min(raw.length(), MAX_LENGTH));
        for (int i = 0; i < raw.length() && clean.length() < MAX_LENGTH; i++) {
            char c = raw.charAt(i);
            if (c == '§') {
                i++;
                continue;
            }
            if (NameMatcher.isNameChar(c)) {
                clean.append(c);
            } else if (clean.length() > 0 && clean.charAt(clean.length() - 1) != ' ') {
                clean.append(' ');
            }
        }
        return clean.toString().trim();
    }

    /** Lower-case form with look-alike digits folded, used to compare names ("Adm1n" -> "admln"). */
    public static String skeleton(CharSequence text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = Character.toLowerCase(text.charAt(i));
            switch (c) {
                case ' ', '_' -> {
                }
                case '0' -> out.append('o');
                case '1', 'i' -> out.append('l');
                case '3' -> out.append('e');
                case '4' -> out.append('a');
                case '5' -> out.append('s');
                case '7' -> out.append('t');
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    /** Returns why the alias is refused, or null if it is fine. {@code taken} tests other players' skeletons. */
    public static Refusal check(String alias, Predicate<String> taken) {
        String compact = skeleton(alias);
        for (String fragment : STAFF_FRAGMENTS) {
            if (compact.contains(fragment)) {
                return Refusal.STAFF_TITLE;
            }
        }
        if (STAFF_WORDS.contains(compact)) {
            return Refusal.STAFF_TITLE;
        }
        if (taken.test(compact)) {
            return Refusal.PLAYER_NAME;
        }
        for (int length = MIN_GLUED_NAME; length < compact.length(); length++) {
            if (taken.test(compact.substring(0, length)) || taken.test(compact.substring(compact.length() - length))) {
                return Refusal.PLAYER_NAME;
            }
        }
        for (String word : alias.split("[ _]+")) {
            if (word.isEmpty()) {
                continue;
            }
            String ws = skeleton(word);
            if (STAFF_WORDS.contains(ws)) {
                return Refusal.STAFF_TITLE;
            }
            if (taken.test(ws)) {
                return Refusal.PLAYER_NAME;
            }
        }
        return null;
    }

    private static String[] skeletons(String... words) {
        String[] out = new String[words.length];
        for (int i = 0; i < words.length; i++) {
            out[i] = skeleton(words[i].toLowerCase(Locale.ROOT));
        }
        return out;
    }
}
