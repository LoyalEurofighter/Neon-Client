package com.neonclient.config;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.server.integrated.IntegratedServer;

import java.util.Locale;
import java.util.Objects;

/**
 * Identifies the active server or singleplayer world and dimension for {@link WorldDataStore}.
 */
public record WorldScope(String worldKey, String dimensionKey) {
    public static final String UNKNOWN_WORLD = "unknown";
    public static final String UNKNOWN_DIMENSION = "minecraft_overworld";

    public WorldScope {
        worldKey = sanitizeKey(worldKey, UNKNOWN_WORLD);
        dimensionKey = sanitizeKey(dimensionKey, UNKNOWN_DIMENSION);
    }

    /**
     * Resolves the current server/singleplayer world + dimension from {@link MinecraftClient},
     * or {@code null} if not currently in a world.
     */
    public static WorldScope current(MinecraftClient mc) {
        if (mc == null || mc.world == null) {
            return null;
        }
        String worldKey = resolveWorldKey(mc);
        String dimKey = mc.world.getRegistryKey().getValue().toString();
        return new WorldScope(worldKey, dimKey);
    }

    private static String resolveWorldKey(MinecraftClient mc) {
        ServerInfo server = mc.getCurrentServerEntry();
        if (server != null && server.address != null && !server.address.isBlank()) {
            return forServerAddress(server.address);
        }
        IntegratedServer integrated = mc.getServer();
        if (integrated != null) {
            String levelName = integrated.getSaveProperties().getLevelName();
            return forSingleplayerWorld(levelName);
        }
        return UNKNOWN_WORLD;
    }

    /** Normalizes a multiplayer server address (lowercased, default :25565 stripped) into a safe key. */
    public static String forServerAddress(String address) {
        if (address == null || address.isBlank()) {
            return UNKNOWN_WORLD;
        }
        String normalized = address.trim().toLowerCase(Locale.ROOT);
        if (normalized.endsWith(":25565")) {
            normalized = normalized.substring(0, normalized.length() - ":25565".length());
        }
        return "mp_" + sanitizeKey(normalized, UNKNOWN_WORLD);
    }

    /** Normalizes a singleplayer world name into a safe key. */
    public static String forSingleplayerWorld(String levelName) {
        if (levelName == null || levelName.isBlank()) {
            return UNKNOWN_WORLD;
        }
        return "sp_" + sanitizeKey(levelName.trim().toLowerCase(Locale.ROOT), UNKNOWN_WORLD);
    }

    /**
     * Sanitizes any user/server-controlled string into a path-safe single directory/file segment.
     * Prevents path traversal ({@code ..}, slashes, drive letters, etc.).
     */
    public static String sanitizeKey(String raw, String fallback) {
        Objects.requireNonNull(fallback, "fallback");
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String cleaned = raw.trim()
                .replaceAll("[^a-zA-Z0-9._-]", "_")
                .replaceAll("\\.{2,}", "_");
        while (cleaned.startsWith(".") || cleaned.startsWith("_")) {
            cleaned = cleaned.substring(1);
        }
        while (cleaned.endsWith(".") || cleaned.endsWith("_")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }
        if (cleaned.isEmpty()) {
            return fallback;
        }
        if (cleaned.length() > 96) {
            cleaned = cleaned.substring(0, 96);
        }
        return cleaned;
    }
}
