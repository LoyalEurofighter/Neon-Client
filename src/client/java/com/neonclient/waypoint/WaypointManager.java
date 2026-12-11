package com.neonclient.waypoint;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.neonclient.config.WorldDataStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Manages named waypoints and automatic Last Death markers per-server/world using {@link WorldDataStore}.
 */
public class WaypointManager {
    public static final String NAMESPACE = "waypoints";
    public static final String DEATH_MARKER_NAME = "Last Death";
    public static final int DEFAULT_COLOR = 0xFF00E5FF;
    public static final int DEATH_COLOR = 0xFFFF3344;

    private final WorldDataStore store;
    private final List<Waypoint> waypoints = new ArrayList<>();
    private String loadedWorldKey;

    public WaypointManager(WorldDataStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    public synchronized void loadForWorld(String worldKey) {
        if (worldKey == null || worldKey.isBlank()) {
            return;
        }
        if (worldKey.equals(loadedWorldKey)) {
            return;
        }
        loadedWorldKey = worldKey;
        waypoints.clear();
        Optional<JsonObject> loaded = store.loadWorldData(worldKey, NAMESPACE);
        if (loaded.isPresent() && loaded.get().has("items") && loaded.get().get("items").isJsonArray()) {
            for (JsonElement elem : loaded.get().getAsJsonArray("items")) {
                if (elem.isJsonObject()) {
                    Waypoint wp = Waypoint.fromJson(elem.getAsJsonObject());
                    if (wp != null && !wp.name().isEmpty()) {
                        waypoints.add(wp);
                    }
                }
            }
        }
    }

    public synchronized void clearSession() {
        loadedWorldKey = null;
        waypoints.clear();
    }

    public synchronized List<Waypoint> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(waypoints));
    }

    public synchronized void addOrReplace(String worldKey, Waypoint wp) {
        loadForWorld(worldKey);
        waypoints.removeIf(existing -> existing.name().equalsIgnoreCase(wp.name()));
        waypoints.add(wp);
        save(worldKey);
    }

    public synchronized void setDeathMarker(String worldKey, int x, int y, int z, String dimension) {
        addOrReplace(worldKey, new Waypoint(DEATH_MARKER_NAME, x, y, z, dimension, DEATH_COLOR, true));
    }

    public synchronized boolean remove(String worldKey, String name) {
        loadForWorld(worldKey);
        boolean removed = waypoints.removeIf(wp -> wp.name().equalsIgnoreCase(name.trim()));
        if (removed) {
            save(worldKey);
        }
        return removed;
    }

    public synchronized void clear(String worldKey) {
        loadForWorld(worldKey);
        waypoints.clear();
        save(worldKey);
    }

    public synchronized Waypoint find(String name) {
        if (name == null) return null;
        String lower = name.trim().toLowerCase(Locale.ROOT);
        for (Waypoint wp : waypoints) {
            if (wp.name().toLowerCase(Locale.ROOT).equals(lower)) {
                return wp;
            }
        }
        return null;
    }

    private void save(String worldKey) {
        if (worldKey == null || worldKey.isBlank()) {
            return;
        }
        JsonObject payload = new JsonObject();
        JsonArray arr = new JsonArray();
        for (Waypoint wp : waypoints) {
            arr.add(wp.toJson());
        }
        payload.add("items", arr);
        store.saveWorldData(worldKey, NAMESPACE, payload);
    }
}
