package com.neonclient.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FuzzySearchTest {
    @Test
    void scoresExactPrefixSubstringAndSubsequence() {
        int exact = FuzzySearch.score("ShulkerPeek", "ShulkerPeek");
        int prefix = FuzzySearch.score("Shulk", "ShulkerPeek");
        int subseq = FuzzySearch.score("shpk", "ShulkerPeek");
        int miss = FuzzySearch.score("xyz", "ShulkerPeek");

        assertTrue(exact > prefix);
        assertTrue(prefix > subseq);
        assertTrue(subseq > 0);
        assertEquals(-1, miss);
        assertTrue(FuzzySearch.matches("tw", "TimeWeather"));
    }
}
