package com.neonclient.event.events;

import com.neonclient.event.Event;

/**
 * Fired when the client disconnects from a world or server so modules can reset transient state.
 */
public final class DisconnectEvent extends Event {
    public static final DisconnectEvent INSTANCE = new DisconnectEvent();

    private DisconnectEvent() {
    }
}
