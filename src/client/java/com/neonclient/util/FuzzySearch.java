package com.neonclient.util;

import java.util.Locale;

/**
 * Pure-Java fuzzy subsequence matcher & scorer for the ClickGUI Search panel.
 * Returns {@code -1} when {@code query} does not match {@code candidate}; higher scores indicate
 * tighter matches (exact > prefix > contiguous substring > subsequence).
 */
public final class FuzzySearch {
    private FuzzySearch() {
    }

    public static int score(String query, String candidate) {
        if (candidate == null || candidate.isEmpty()) {
            return -1;
        }
        if (query == null || query.isBlank()) {
            return 0;
        }
        String q = query.trim().toLowerCase(Locale.ROOT);
        String c = candidate.toLowerCase(Locale.ROOT);

        if (c.equals(q)) {
            return 1000;
        }
        if (c.startsWith(q)) {
            return 800 - (c.length() - q.length());
        }
        int subIdx = c.indexOf(q);
        if (subIdx >= 0) {
            return 600 - subIdx * 4 - (c.length() - q.length());
        }

        // Subsequence match with bonus for consecutive characters and word-boundary hits
        int qi = 0;
        int score = 0;
        int consecutive = 0;
        for (int ci = 0; ci < c.length() && qi < q.length(); ci++) {
            if (c.charAt(ci) == q.charAt(qi)) {
                qi++;
                consecutive++;
                score += 10 + consecutive * 5;
                if (ci == 0 || !Character.isLetterOrDigit(candidate.charAt(ci - 1))
                        || Character.isUpperCase(candidate.charAt(ci))) {
                    score += 12;
                }
            } else {
                consecutive = 0;
            }
        }
        if (qi < q.length()) {
            return -1;
        }
        return Math.max(1, score - (c.length() - q.length()));
    }

    public static boolean matches(String query, String candidate) {
        return score(query, candidate) >= 0;
    }
}
