package com.neonclient.module.impl.render.nameprotect;

import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Validates and normalizes client-side display aliases for {@code NameProtect}.
 * Rejects reserved staff-impersonation titles and aliases that collide with
 * another online player's normalized name skeleton.
 */
public final class AliasPolicy {
    public static final int MAX_LENGTH = 16;

    private static final Set<String> RESERVED_TITLES = Set.of(
            "admin", "owner", "mod", "moderator", "staff", "helper",
            "dev", "developer", "operator", "op", "builder", "manager", "console"
    );

    public enum Refusal {
        RESERVED_TITLE("staff or reserved titles are not allowed"),
        LOOKALIKE("matches another player currently online");

        private final String reason;

        Refusal(String reason) {
            this.reason = reason;
        }

        public String reason() {
            return reason;
        }
    }

    private AliasPolicy() {
    }

    /**
     * Strips control characters and formatting codes, trims whitespace, and clamps length.
     */
    public static String sanitize(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(Math.min(raw.length(), MAX_LENGTH));
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\u00A7') {
                i++; // skip formatting code character
                continue;
            }
            if (c >= 32 && c != 127) {
                sb.append(c);
            }
        }
        String cleaned = sb.toString().trim();
        return cleaned.length() > MAX_LENGTH ? cleaned.substring(0, MAX_LENGTH) : cleaned;
    }

    /**
     * Produces a lowercase alphanumeric skeleton with common leetspeak/lookalike characters folded
     * so visually similar names can be compared reliably.
     */
    public static String skeleton(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            char mapped = switch (c) {
                case '0' -> 'o';
                case '1', '!', '|' -> 'l';
                case '3' -> 'e';
                case '4', '@' -> 'a';
                case '5', '$' -> 's';
                case '7' -> 't';
                default -> c;
            };
            if ((mapped >= 'a' && mapped <= 'z') || (mapped >= '0' && mapped <= '9')) {
                sb.append(mapped);
            }
        }
        return sb.toString();
    }

    /**
     * Checks whether the sanitized alias is acceptable.
     *
     * @param alias               sanitized alias string
     * @param conflictsWithOnline predicate testing whether a normalized skeleton matches an online player
     * @return {@code null} if allowed, or a {@link Refusal} explaining why it was rejected
     */
    public static Refusal check(String alias, Predicate<String> conflictsWithOnline) {
        if (alias == null || alias.isEmpty()) {
            return null;
        }
        String skel = skeleton(alias);
        if (skel.isEmpty()) {
            return null;
        }
        if (RESERVED_TITLES.contains(skel)) {
            return Refusal.RESERVED_TITLE;
        }
        if (conflictsWithOnline != null && conflictsWithOnline.test(skel)) {
            return Refusal.LOOKALIKE;
        }
        return null;
    }
}
