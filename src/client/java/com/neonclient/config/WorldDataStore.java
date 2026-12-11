package com.neonclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Per-server / per-world (+ optional per-dimension) JSON persistence store, kept separate from
 * global {@link ConfigManager} profiles. Uses the same atomic {@code .tmp} -> target write and
 * {@code .bak} backup/recovery semantics as {@link ConfigManager}.
 *
 * <p>Directory layout under {@code config/neon-client/worlds/}:
 * <ul>
 *   <li>World-level (shared across dimensions, e.g. Waypoints): {@code <worldKey>/<namespace>.json}</li>
 *   <li>Dimension-scoped (e.g. Death Markers, Stash Logs): {@code <worldKey>/dimensions/<dimensionKey>/<namespace>.json}</li>
 * </ul>
 */
public class WorldDataStore {
    public static final int SCHEMA_VERSION = 1;

    private static final Logger LOGGER = LoggerFactory.getLogger("NeonClient/WorldData");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path worldsDir;

    public WorldDataStore(Path worldsDir) {
        this.worldsDir = Objects.requireNonNull(worldsDir, "worldsDir");
    }

    public Path getWorldsDir() {
        return worldsDir;
    }

    /** Path for a world-level namespace file (shared across dimensions of the same server/world). */
    public Path getWorldFile(String worldKey, String namespace) {
        String safeWorld = WorldScope.sanitizeKey(worldKey, WorldScope.UNKNOWN_WORLD);
        String safeNs = WorldScope.sanitizeKey(namespace, "data");
        return worldsDir.resolve(safeWorld).resolve(safeNs + ".json");
    }

    /** Path for a dimension-scoped namespace file within a server/world. */
    public Path getDimensionFile(String worldKey, String dimensionKey, String namespace) {
        String safeWorld = WorldScope.sanitizeKey(worldKey, WorldScope.UNKNOWN_WORLD);
        String safeDim = WorldScope.sanitizeKey(dimensionKey, WorldScope.UNKNOWN_DIMENSION);
        String safeNs = WorldScope.sanitizeKey(namespace, "data");
        return worldsDir.resolve(safeWorld).resolve("dimensions").resolve(safeDim).resolve(safeNs + ".json");
    }

    public synchronized boolean saveWorldData(WorldScope scope, String namespace, JsonObject payload) {
        Objects.requireNonNull(scope, "scope");
        return saveWorldData(scope.worldKey(), namespace, payload);
    }

    public synchronized boolean saveWorldData(String worldKey, String namespace, JsonObject payload) {
        return writeAtomic(getWorldFile(worldKey, namespace), payload);
    }

    public synchronized Optional<JsonObject> loadWorldData(WorldScope scope, String namespace) {
        Objects.requireNonNull(scope, "scope");
        return loadWorldData(scope.worldKey(), namespace);
    }

    public synchronized Optional<JsonObject> loadWorldData(String worldKey, String namespace) {
        return readWithBackupFallback(getWorldFile(worldKey, namespace));
    }

    public synchronized boolean deleteWorldData(String worldKey, String namespace) {
        return deleteWithBackup(getWorldFile(worldKey, namespace));
    }

    public synchronized boolean saveDimensionData(WorldScope scope, String namespace, JsonObject payload) {
        Objects.requireNonNull(scope, "scope");
        return saveDimensionData(scope.worldKey(), scope.dimensionKey(), namespace, payload);
    }

    public synchronized boolean saveDimensionData(String worldKey, String dimensionKey, String namespace, JsonObject payload) {
        return writeAtomic(getDimensionFile(worldKey, dimensionKey, namespace), payload);
    }

    public synchronized Optional<JsonObject> loadDimensionData(WorldScope scope, String namespace) {
        Objects.requireNonNull(scope, "scope");
        return loadDimensionData(scope.worldKey(), scope.dimensionKey(), namespace);
    }

    public synchronized Optional<JsonObject> loadDimensionData(String worldKey, String dimensionKey, String namespace) {
        return readWithBackupFallback(getDimensionFile(worldKey, dimensionKey, namespace));
    }

    public synchronized boolean deleteDimensionData(String worldKey, String dimensionKey, String namespace) {
        return deleteWithBackup(getDimensionFile(worldKey, dimensionKey, namespace));
    }

    public synchronized List<String> listWorlds() {
        if (!Files.exists(worldsDir)) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>();
        try (Stream<Path> stream = Files.list(worldsDir)) {
            stream.filter(Files::isDirectory)
                    .map(p -> p.getFileName().toString())
                    .sorted()
                    .forEach(result::add);
        } catch (IOException e) {
            LOGGER.error("Failed to list worlds in '{}'", worldsDir, e);
        }
        return result;
    }

    private boolean writeAtomic(Path target, JsonObject payload) {
        Objects.requireNonNull(payload, "payload");
        Path parent = target.getParent();
        Path tmp = target.resolveSibling(target.getFileName().toString() + ".tmp");
        Path bak = target.resolveSibling(target.getFileName().toString() + ".bak");

        JsonObject envelope = new JsonObject();
        envelope.addProperty("schemaVersion", SCHEMA_VERSION);
        envelope.add("data", payload);

        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(tmp, GSON.toJson(envelope), StandardCharsets.UTF_8);

            if (Files.exists(target)) {
                Files.copy(target, bak, StandardCopyOption.REPLACE_EXISTING);
            }

            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            LOGGER.error("Failed to write world data '{}'", target, e);
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
            }
            return false;
        }
    }

    private Optional<JsonObject> readWithBackupFallback(Path target) {
        Optional<JsonObject> primary = tryReadFile(target);
        if (primary.isPresent()) {
            return primary;
        }
        Path bak = target.resolveSibling(target.getFileName().toString() + ".bak");
        if (Files.exists(bak)) {
            LOGGER.warn("Primary world data '{}' missing or corrupt; attempting recovery from backup '{}'", target, bak);
            Optional<JsonObject> recovered = tryReadFile(bak);
            if (recovered.isPresent()) {
                writeAtomic(target, recovered.get());
                return recovered;
            }
        }
        return Optional.empty();
    }

    private Optional<JsonObject> tryReadFile(Path file) {
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            JsonElement parsed = JsonParser.parseString(raw);
            if (parsed == null || !parsed.isJsonObject()) {
                LOGGER.warn("World data file '{}' is not a JSON object", file);
                return Optional.empty();
            }
            JsonObject root = parsed.getAsJsonObject();
            if (root.has("schemaVersion") && root.get("schemaVersion").isJsonPrimitive()) {
                int version = root.get("schemaVersion").getAsInt();
                if (version > SCHEMA_VERSION) {
                    LOGGER.warn("Loading world data '{}' with newer schemaVersion {} (supported: {})", file, version, SCHEMA_VERSION);
                }
            }
            if (root.has("data") && root.get("data").isJsonObject()) {
                return Optional.of(root.getAsJsonObject("data"));
            }
            // Fallback for unwrapped JSON objects
            return Optional.of(root);
        } catch (Exception e) {
            LOGGER.error("Failed to read world data file '{}'", file, e);
            return Optional.empty();
        }
    }

    private boolean deleteWithBackup(Path target) {
        Path bak = target.resolveSibling(target.getFileName().toString() + ".bak");
        try {
            boolean deleted = Files.deleteIfExists(target);
            Files.deleteIfExists(bak);
            return deleted;
        } catch (IOException e) {
            LOGGER.error("Failed to delete world data '{}'", target, e);
            return false;
        }
    }
}
