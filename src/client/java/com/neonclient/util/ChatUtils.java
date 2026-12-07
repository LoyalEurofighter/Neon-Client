package com.neonclient.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Client-side chat notification helpers with a consistent {@code [Neon]} prefix.
 */
public final class ChatUtils {
    private ChatUtils() {
    }

    public static void info(String message) {
        send(Formatting.GRAY, message);
    }

    public static void success(String message) {
        send(Formatting.GREEN, message);
    }

    public static void warn(String message) {
        send(Formatting.YELLOW, message);
    }

    public static void error(String message) {
        send(Formatting.RED, message);
    }

    private static void send(Formatting bodyColor, String message) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.inGameHud == null || mc.inGameHud.getChatHud() == null) {
            return;
        }
        MutableText prefix = Text.literal("[")
                .formatted(Formatting.DARK_GRAY)
                .append(Text.literal("Neon").formatted(Formatting.AQUA))
                .append(Text.literal("] ").formatted(Formatting.DARK_GRAY))
                .append(Text.literal(message).formatted(bodyColor));
        mc.execute(() -> mc.inGameHud.getChatHud().addMessage(prefix));
    }
}
