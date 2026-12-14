package com.neonclient.config;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class WorldDataStoreTest {
    @Test
    void savesLoadsIsolatesDimensionsAndRecoversFromBackup(@TempDir Path tempDir) throws Exception {
        WorldDataStore store = new WorldDataStore(tempDir);
        WorldScope overworld = new WorldScope(WorldScope.forServerAddress("Play.Example.Net:25565"), "minecraft:overworld");
        WorldScope nether = new WorldScope(WorldScope.forServerAddress("play.example.net"), "minecraft:the_nether");

        assertEquals(overworld.worldKey(), nether.worldKey());
        assertNotEquals(overworld.dimensionKey(), nether.dimensionKey());

        JsonObject owDeath = new JsonObject();
        owDeath.addProperty("x", 120);
        owDeath.addProperty("z", -45);

        JsonObject netherDeath = new JsonObject();
        netherDeath.addProperty("x", 15);
        netherDeath.addProperty("z", -6);

        // Save twice so .bak is populated
        assertTrue(store.saveDimensionData(overworld, "death_marker", owDeath));
        assertTrue(store.saveDimensionData(overworld, "death_marker", owDeath));
        assertTrue(store.saveDimensionData(nether, "death_marker", netherDeath));

        // Corrupt primary overworld file -> should recover from .bak
        Path owFile = store.getDimensionFile(overworld.worldKey(), overworld.dimensionKey(), "death_marker");
        Files.writeString(owFile, "{ broken json", StandardCharsets.UTF_8);

        Optional<JsonObject> loadedOw = store.loadDimensionData(overworld, "death_marker");
        Optional<JsonObject> loadedNether = store.loadDimensionData(nether, "death_marker");
        assertTrue(loadedOw.isPresent());
        assertTrue(loadedNether.isPresent());
        assertEquals(120, loadedOw.get().get("x").getAsInt());
        assertEquals(15, loadedNether.get().get("x").getAsInt());

        // World-level data (shared across dimensions)
        JsonObject waypoints = new JsonObject();
        waypoints.addProperty("count", 3);
        assertTrue(store.saveWorldData(overworld, "waypoints", waypoints));
        assertEquals(3, store.loadWorldData(nether, "waypoints").orElseThrow().get("count").getAsInt());

        assertEquals(List.of("mp_play.example.net"), store.listWorlds());
        assertTrue(store.deleteWorldData(overworld.worldKey(), "waypoints"));
        assertTrue(store.loadWorldData(overworld, "waypoints").isEmpty());
    }

    @Test
    void sanitizesKeysAgainstPathTraversal(@TempDir Path tempDir) {
        WorldDataStore store = new WorldDataStore(tempDir);
        String sanitized = WorldScope.sanitizeKey("../../etc/passwd", "fallback");
        assertFalse(sanitized.contains(".."));
        assertFalse(sanitized.contains("/"));
        assertFalse(sanitized.contains("\\"));

        Path resolved = store.getWorldFile("../../escape", "../ns").normalize();
        assertTrue(resolved.startsWith(tempDir.normalize()));
    }
}
