package com.neonclient.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChatDeduplicatorTest {
    @Test
    void countsConsecutiveDuplicatesAndMatchesKeywords() {
        ChatDeduplicator dedup = new ChatDeduplicator();
        assertEquals(1, dedup.record("Welcome to SMP!"));
        assertEquals(2, dedup.record("Welcome to SMP!"));
        assertEquals(3, dedup.record("Welcome to SMP!"));
        assertEquals(1, dedup.record("Different line"));
        assertEquals(1, dedup.record("Welcome to SMP!"));

        assertTrue(ChatDeduplicator.matchesAnyKeyword("Found a Stash near 100 200", "raid, stash, coords"));
        assertFalse(ChatDeduplicator.matchesAnyKeyword("Hello world", "raid, stash, coords"));
        assertFalse(ChatDeduplicator.matchesAnyKeyword("Hello world", ""));
    }
}
