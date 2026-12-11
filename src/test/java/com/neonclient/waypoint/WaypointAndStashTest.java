package com.neonclient.waypoint;

import com.neonclient.config.WorldDataStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class WaypointAndStashTest {
    @Test
    void convertsOverworldNetherAndPersistsWaypoints(@TempDir Path tempDir) {
        WorldDataStore store = new WorldDataStore(tempDir);
        WaypointManager mgr = new WaypointManager(store);

        Waypoint base = new Waypoint("Base", 800, 64, -160, Waypoint.OVERWORLD, 0xFF00E5FF, false);
        double[] inNether = base.resolveInDimension(Waypoint.NETHER);
        assertNotNull(inNether);
        assertEquals(100.5, inNether[0], 1e-6);
        assertEquals(-19.5, inNether[2], 1e-6);
        assertNull(base.resolveInDimension(Waypoint.END));

        mgr.addOrReplace("mp_smp.test", base);
        mgr.setDeathMarker("mp_smp.test", 10, 70, 20, Waypoint.OVERWORLD);

        WaypointManager reloaded = new WaypointManager(store);
        reloaded.loadForWorld("mp_smp.test");
        assertEquals(2, reloaded.getAll().size());
        assertNotNull(reloaded.find("Base"));
        assertNotNull(reloaded.find(WaypointManager.DEATH_MARKER_NAME));
    }

    @Test
    void clustersAdjacentChunksAndDeduplicatesReloads(@TempDir Path tempDir) {
        WorldDataStore store = new WorldDataStore(tempDir);
        StashLogManager stash = new StashLogManager(store);

        assertTrue(stash.recordChunk("mp_smp.test", Waypoint.OVERWORLD, 10, 20, -20, 4, 8, "4 chests", 1000L));
        // Exact reload -> deduplicated
        assertFalse(stash.recordChunk("mp_smp.test", Waypoint.OVERWORLD, 10, 20, -20, 4, 8, "4 chests", 2000L));
        // Adjacent chunk within radius 2 -> clustered
        assertFalse(stash.recordChunk("mp_smp.test", Waypoint.OVERWORLD, 11, 21, -20, 3, 6, "3 chests", 3000L));
        // Far chunk -> new cluster
        assertTrue(stash.recordChunk("mp_smp.test", Waypoint.OVERWORLD, 50, 50, -30, 5, 10, "5 chests", 4000L));

        assertEquals(2, stash.getAll().size());
        assertEquals(2, stash.getAll().get(0).chunksClustered());
        assertEquals(7, stash.getAll().get(0).storageCount());
    }
}
