package com.neonclient.event.events;

import com.neonclient.event.Event;
import net.minecraft.client.world.ClientWorld;

/**
 * Fired when the active client world changes (joining a world, switching dimensions, or leaving).
 */
public final class WorldChangeEvent extends Event {
    private final ClientWorld world;

    public WorldChangeEvent(ClientWorld world) {
        this.world = world;
    }

    public ClientWorld getWorld() {
        return world;
    }
}
