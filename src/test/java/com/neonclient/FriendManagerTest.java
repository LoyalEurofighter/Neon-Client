package com.neonclient;

import com.neonclient.friend.FriendManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FriendManagerTest {
    @Test
    void caseInsensitiveFriendOperations() {
        FriendManager fm = new FriendManager();
        assertTrue(fm.add("Steve"));
        assertFalse(fm.add("steve"));
        assertTrue(fm.isFriend("STEVE"));
        assertTrue(fm.remove("sTeVe"));
        assertFalse(fm.isFriend("Steve"));
    }
}
