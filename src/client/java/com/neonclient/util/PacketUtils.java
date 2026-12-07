package com.neonclient.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.Packet;

/**
 * Wrapper for sending client-to-server packets safely.
 */
public final class PacketUtils {
    private PacketUtils() {
    }

    public static boolean send(Packet<?> packet) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getNetworkHandler() == null || packet == null) {
            return false;
        }
        mc.getNetworkHandler().sendPacket(packet);
        return true;
    }
}
