package com.neonclient.event.events;

import com.neonclient.event.CancellableEvent;
import net.minecraft.network.packet.Packet;

/**
 * Cancellable packet events.
 *
 * <p><b>Thread-safety rule:</b> Netty packet handlers run on network I/O threads,
 * NOT the main Minecraft client thread. Keep listeners lock-free/read-only, or
 * marshal game-state mutations onto the main thread with {@code mc.execute(...)}.
 */
public abstract class PacketEvent extends CancellableEvent {
    private final Packet<?> packet;

    protected PacketEvent(Packet<?> packet) {
        this.packet = packet;
    }

    public Packet<?> getPacket() {
        return packet;
    }

    public static final class Send extends PacketEvent {
        public Send(Packet<?> packet) {
            super(packet);
        }
    }

    public static final class Receive extends PacketEvent {
        public Receive(Packet<?> packet) {
            super(packet);
        }
    }
}
