package com.neonclient.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * Isolates common player state checks behind a small wrapper so MC updates only touch one place.
 */
public final class PlayerUtils {
    private PlayerUtils() {
    }

    public static boolean isInGame() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc != null && mc.player != null && mc.world != null;
    }

    public static boolean isMoving(ClientPlayerEntity player) {
        if (player == null) {
            return false;
        }
        return Math.abs(player.forwardSpeed) > 1e-4f || Math.abs(player.sidewaysSpeed) > 1e-4f;
    }

    public static boolean isMovingForward(ClientPlayerEntity player) {
        return player != null && player.forwardSpeed > 1e-4f;
    }

    public static int getFoodLevel(ClientPlayerEntity player) {
        return player == null ? 0 : player.getHungerManager().getFoodLevel();
    }

    public static boolean isUsingItem(ClientPlayerEntity player) {
        return player != null && player.isUsingItem();
    }
}
