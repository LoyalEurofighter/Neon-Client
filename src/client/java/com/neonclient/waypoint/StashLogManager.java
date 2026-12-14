package com.neonclient.waypoint;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.neonclient.config.WorldDataStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Multi-chunk stash/base coordinate logger with 8-neighbor clustering, reload deduplication,
 * and persistent per-world storage via {@link WorldDataStore}.
 */
public class StashLogManager {
    public static final String NAMESPACE = "stashes";
    public static final int CLUSTER_CHUNK_RADIUS = 2;

    public record StashEntry(
            int chunkX,
            int chunkZ,
            int blockX,
            int blockY,
            int blockZ,
            String dimension,
            int storageCount,
            int totalParts,
            int chunksClustered,
            String summary,
            long timestampMs
    ) {
        public JsonObject toJson() {
            JsonObject obj = new JsonObject();
            obj.addProperty("chunkX", chunkX);
            obj.addProperty("chunkZ", chunkZ);
            obj.addProperty("blockX", blockX);
            obj.addProperty("blockY", blockY);
            obj.addProperty("blockZ", blockZ);
            obj.addProperty("dimension", dimension);
            obj.addProperty("storageCount", storageCount);
            obj.addProperty("totalParts", totalParts);
            obj.addProperty("chunksClustered", chunksClustered);
            obj.addProperty("summary", summary);
            obj.addProperty("timestampMs", timestampMs);
            return obj;
        }

        public static StashEntry fromJson(JsonObject obj) {
            if (obj == null) return null;
            return new StashEntry(
                    obj.has("chunkX") ? obj.get("chunkX").getAsInt() : 0,
                    obj.has("chunkZ") ? obj.get("chunkZ").getAsInt() : 0,
                    obj.has("blockX") ? obj.get("blockX").getAsInt() : 0,
                    obj.has("blockY") ? obj.get("blockY").getAsInt() : 0,
                    obj.has("blockZ") ? obj.get("blockZ").getAsInt() : 0,
                    obj.has("dimension") ? obj.get("dimension").getAsString() : Waypoint.OVERWORLD,
                    obj.has("storageCount") ? obj.get("storageCount").getAsInt() : 0,
                    obj.has("totalParts") ? obj.get("totalParts").getAsInt() : 0,
                    obj.has("chunksClustered") ? obj.get("chunksClustered").getAsInt() : 1,
                    obj.has("summary") ? obj.get("summary").getAsString() : "",
                    obj.has("timestampMs") ? obj.get("timestampMs").getAsLong() : 0L
            );
        }
    }

    private final WorldDataStore store;
    private final List<StashEntry> entries = new ArrayList<>();
    private String loadedWorldKey;

    public StashLogManager(WorldDataStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    public synchronized void loadForWorld(String worldKey) {
        if (worldKey == null || worldKey.isBlank() || worldKey.equals(loadedWorldKey)) {
            return;
        }
        loadedWorldKey = worldKey;
        entries.clear();
        Optional<JsonObject> loaded = store.loadWorldData(worldKey, NAMESPACE);
        if (loaded.isPresent() && loaded.get().has("items") && loaded.get().get("items").isJsonArray()) {
            for (JsonElement elem : loaded.get().getAsJsonArray("items")) {
                if (elem.isJsonObject()) {
                    StashEntry e = StashEntry.fromJson(elem.getAsJsonObject());
                    if (e != null) {
                        entries.add(e);
                    }
                }
            }
        }
    }

    /**
     * Records a flagged chunk into the persistent stash log.
     * Deduplicates exact chunk reloads and merges adjacent chunks within {@link #CLUSTER_CHUNK_RADIUS}
     * into a single cluster entry.
     *
     * @return {@code true} if a brand-new stash cluster was created.
     */
    public synchronized boolean recordChunk(
            String worldKey,
            String dimension,
            int chunkX,
            int chunkZ,
            int blockY,
            int storageCount,
            int totalParts,
            String summary,
            long nowMs
    ) {
        loadForWorld(worldKey);
        for (int i = 0; i < entries.size(); i++) {
            StashEntry existing = entries.get(i);
            if (!existing.dimension().equals(dimension)) {
                continue;
            }
            int dx = Math.abs(existing.chunkX() - chunkX);
            int dz = Math.abs(existing.chunkZ() - chunkZ);
            if (dx == 0 && dz == 0) {
                // Reload of the same chunk: update counts if higher, do not duplicate
                if (totalParts > existing.totalParts() || storageCount > existing.storageCount()) {
                    entries.set(i, new StashEntry(
                            chunkX, chunkZ, existing.blockX(), blockY, existing.blockZ(), dimension,
                            Math.max(existing.storageCount(), storageCount),
                            Math.max(existing.totalParts(), totalParts),
                            existing.chunksClustered(), summary, nowMs
                    ));
                    save(worldKey);
                }
                return false;
            }
            if (dx <= CLUSTER_CHUNK_RADIUS && dz <= CLUSTER_CHUNK_RADIUS) {
                // Cluster adjacent chunk into existing base/stash entry
                entries.set(i, new StashEntry(
                        existing.chunkX(), existing.chunkZ(),
                        existing.blockX(), existing.blockY(), existing.blockZ(),
                        dimension,
                        existing.storageCount() + storageCount,
                        existing.totalParts() + totalParts,
                        existing.chunksClustered() + 1,
                        summary, nowMs
                ));
                save(worldKey);
                return false;
            }
        }

        StashEntry fresh = new StashEntry(
                chunkX, chunkZ,
                chunkX * 16 + 8, blockY, chunkZ * 16 + 8,
                dimension, storageCount, totalParts, 1, summary, nowMs
        );
        entries.add(fresh);
        save(worldKey);
        return true;
    }

    public synchronized List<StashEntry> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    public synchronized void clear(String worldKey) {
        loadForWorld(worldKey);
        entries.clear();
        save(worldKey);
    }

    private void save(String worldKey) {
        if (worldKey == null || worldKey.isBlank()) return;
        JsonObject payload = new JsonObject();
        JsonArray arr = new JsonArray();
        for (StashEntry e : entries) {
            arr.add(e.toJson());
        }
        payload.add("items", arr);
        store.saveWorldData(worldKey, NAMESPACE, payload);
    }
}
