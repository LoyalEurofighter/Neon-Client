package com.neonclient.event.events;

import com.neonclient.event.Event;

/**
 * Fired on the main client thread during each tick, ONLY when both
 * {@code mc.player != null} and {@code mc.world != null}.
 */
public abstract class InGameTickEvent extends Event {
    public static final class Pre extends InGameTickEvent {
        public static final Pre INSTANCE = new Pre();

        private Pre() {
        }
    }

    public static final class Post extends InGameTickEvent {
        public static final Post INSTANCE = new Post();

        private Post() {
        }
    }
}
